import backend.ReviewApp;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Get account information from the endpoint
 */
public class AccountInformationTests {

    @Test
    void accountInformationRequiresASession() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/account-information");

        ReviewApp.handleLoadAccountSettings(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    @Test
    void accountInformationReturnsDataForTheAuthenticatedAccount()
            throws IOException, SQLException {
        String testEmail = TestHttpExchange.generateTestEmail();
        boolean accountCreated = false;
        try {
            TestHttpExchange signup = new TestHttpExchange(
                    "email=" + testEmail + "&password=test123", "/api/signup");
            ReviewApp.handleSignup(signup);
            accountCreated = signup.getResponseCode() == 201;
            assertEquals(201, signup.getResponseCode(), signup.responseBody());

            try (Connection conn = ReviewApp.connect();
                 PreparedStatement ps = conn.prepareStatement(
                         "UPDATE Account SET isStaff = TRUE WHERE email = ?")) {
                ps.setString(1, testEmail);
                assertEquals(1, ps.executeUpdate());
            }

            TestHttpExchange login = new TestHttpExchange(
                    "email=" + testEmail + "&password=test123", "/api/login");
            ReviewApp.handleLogin(login);
            assertEquals(200, login.getResponseCode(), login.responseBody());

            Matcher accountIdMatcher = Pattern.compile("\"accountId\":(\\d+)")
                    .matcher(login.responseBody());
            Matcher csrfMatcher = Pattern.compile("\"csrfToken\":\"([^\"]+)\"")
                    .matcher(login.responseBody());
            assertTrue(accountIdMatcher.find(), "Login must return the account id");
            assertTrue(csrfMatcher.find(), "Login must return the CSRF token");
            int accountId = Integer.parseInt(accountIdMatcher.group(1));
            String cookie = login.getResponseHeaders().getFirst("Set-Cookie").split(";", 2)[0];
            String csrfToken = csrfMatcher.group(1);

            TestHttpExchange missingId = authenticatedRequest("", cookie, csrfToken);
            ReviewApp.handleLoadAccountSettings(missingId);
            assertEquals(400, missingId.getResponseCode());

            TestHttpExchange missingReviewsId = new TestHttpExchange("", "/api/my-reviews");
            missingReviewsId.getRequestHeaders().add("Cookie", cookie);
            missingReviewsId.getRequestHeaders().add("X-CSRF-Token", csrfToken);
            ReviewApp.handleMyReviews(missingReviewsId);
            assertEquals(400, missingReviewsId.getResponseCode());

            int otherAccountId = accountId == 1 ? 2 : 1;
            TestHttpExchange mismatchedId = authenticatedRequest(
                    "id=" + otherAccountId, cookie, csrfToken);
            ReviewApp.handleLoadAccountSettings(mismatchedId);
            assertEquals(403, mismatchedId.getResponseCode());

            TestHttpExchange accountInformation = authenticatedRequest(
                    "id=" + accountId, cookie, csrfToken);
            ReviewApp.handleLoadAccountSettings(accountInformation);

            assertEquals(200, accountInformation.getResponseCode(), accountInformation.responseBody());
            assertTrue(accountInformation.getResponseHeaders().getFirst("Content-Type")
                    .startsWith("application/json"));
            assertTrue(accountInformation.responseBody().contains(
                    "\"email\": \"" + testEmail + "\""));
            assertTrue(accountInformation.responseBody().contains("\"isStaff\": true"));
            assertFalse(accountInformation.responseBody().contains("password"));
        } finally {
            if (accountCreated) {
                TestHttpExchange.removeTestAccount(testEmail);
            }
        }
    }

    @Test
    void suppliedAccountIdDoesNotAuthorizeAccountModification() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange(
                "id=1&email=attacker%40example.com", "/api/change-account-information");

        ReviewApp.changeAccountInformation(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    @Test
    void suppliedAccountIdDoesNotAuthorizeReviewDeletion() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange(
                "accountId=1&menuItem=1&menuDate=2026-11-17", "/api/delete-review");

        ReviewApp.handleDeleteReview(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    private static TestHttpExchange authenticatedRequest(
            String body, String cookie, String csrfToken) {
        TestHttpExchange exchange = new TestHttpExchange(body, "/api/account-information");
        exchange.getRequestHeaders().add("Cookie", cookie);
        exchange.getRequestHeaders().add("X-CSRF-Token", csrfToken);
        return exchange;
    }
}
