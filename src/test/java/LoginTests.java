/**
 * Test the login endpoint
 * Author: Jack Brickl
 */
import backend.ReviewApp;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * UnitTests tests the endpoints of the backend under many conditions
 */
public class LoginTests {
    /**
     * Fail login when missing a password
     * @throws IOException if the handler method fails
     */
    @Test
    void loginHandlerMissingPassword() throws IOException {
        String testEmail = TestHttpExchange.generateTestEmail();
        TestHttpExchange exchange = new TestHttpExchange("email=" + testEmail, "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(400, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Email and password are required"));
    }

    /**
     * Fail login when missing an email
     * @throws IOException if the handler method fails
     */
    @Test
    void loginHandlerMissingEmail() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("password=abc12345", "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(400, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Email and password are required"));
    }

    /**
     * Fail login when missing a body
     * @throws IOException if the handler method fails
     */
    @Test
    void loginHandlerMissingBody() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(400, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Email and password are required"));
    }

    /**
     * Fail login when DB_PASSWORD is not set
     * @throws IOException if the handler method fails
     */
    /*
    @Test
    void loginHandlerWithoutValidation() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("email=abc&password=test123",
                "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(500, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Unable to complete login"));
    }
     */

    /**
     * Fail login when the account does not exist in the database
     * @throws IOException if the handler method fails
     */
    @Test
    void loginHandlerWithoutAccount() throws IOException {
        String testEmail = TestHttpExchange.generateTestEmail();
        TestHttpExchange exchange = new TestHttpExchange("email=" + testEmail + "&password=test123",
                "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(401, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Invalid email or password"));
    }

    /**
     * Login complete after signup is complete
     * @throws IOException if the handler method fails
     */
    @Test
    void loginHandlerAfterSignup() throws IOException, SQLException {
        String testEmail = TestHttpExchange.generateTestEmail();
        TestHttpExchange signup = new TestHttpExchange("email=" + testEmail + "&password=b",
                "/api/signup");

        ReviewApp.handleSignup(signup);
        assertEquals(201, signup.getResponseCode());

        try (Connection conn = ReviewApp.connect();
             PreparedStatement ps = conn.prepareStatement("SELECT password FROM Account WHERE email = ?")) {
            ps.setString(1, testEmail);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertTrue(rs.getString("password").startsWith("pbkdf2-sha256$"));
                assertFalse(rs.getString("password").equals("b"));
            }
        }

        TestHttpExchange login = new TestHttpExchange("email=" + testEmail + "&password=b",
                "/api/login");

        ReviewApp.handleLogin(login);

        assertEquals(200, login.getResponseCode());
        Matcher accountIdMatcher = Pattern.compile("\"accountId\":(\\d+)")
                .matcher(login.responseBody());
        assertTrue(accountIdMatcher.find());
        String accountId = accountIdMatcher.group(1);
        assertTrue(login.getResponseHeaders().getFirst("Set-Cookie").contains("HttpOnly"));
        assertTrue(login.getResponseHeaders().getFirst("Set-Cookie").contains("SameSite=Strict"));
        String cookie = login.getResponseHeaders().getFirst("Set-Cookie").split(";", 2)[0];
        Matcher csrfMatcher = Pattern.compile("\"csrfToken\":\"([^\"]+)\"")
                .matcher(login.responseBody());
        assertTrue(csrfMatcher.find());
        String csrfToken = csrfMatcher.group(1);

        TestHttpExchange noCsrf = new TestHttpExchange(
                "id=" + accountId, "/api/account-information");
        noCsrf.getRequestHeaders().add("Cookie", cookie);
        ReviewApp.handleLoadAccountSettings(noCsrf);
        assertEquals(403, noCsrf.getResponseCode());

        TestHttpExchange accountInformation = new TestHttpExchange("id=" + accountId,
                "/api/account-information");
        accountInformation.getRequestHeaders().add("Cookie", cookie);
        accountInformation.getRequestHeaders().add("X-CSRF-Token", csrfToken);
        ReviewApp.handleLoadAccountSettings(accountInformation);
        assertEquals(200, accountInformation.getResponseCode());
        assertTrue(accountInformation.responseBody().contains(testEmail));
        assertTrue(accountInformation.responseBody().contains("\"isStaff\": false"));
        assertFalse(accountInformation.responseBody().contains("password"));

        TestHttpExchange staffRequest = new TestHttpExchange(
                "id=" + accountId, "/api/staff/all-menu-items");
        staffRequest.getRequestHeaders().add("Cookie", cookie);
        staffRequest.getRequestHeaders().add("X-CSRF-Token", csrfToken);
        ReviewApp.handleGetAllMenuItems(staffRequest);
        assertEquals(403, staffRequest.getResponseCode());

        TestHttpExchange logout = new TestHttpExchange("", "/api/logout");
        logout.getRequestHeaders().add("Cookie", cookie);
        logout.getRequestHeaders().add("X-CSRF-Token", csrfToken);
        ReviewApp.handleLogout(logout);
        assertEquals(200, logout.getResponseCode());
        assertTrue(logout.getResponseHeaders().getFirst("Set-Cookie").contains("Max-Age=0"));

        TestHttpExchange afterLogout = new TestHttpExchange("", "/api/my-reviews");
        afterLogout.getRequestHeaders().add("Cookie", cookie);
        afterLogout.getRequestHeaders().add("X-CSRF-Token", csrfToken);
        ReviewApp.handleMyReviews(afterLogout);
        assertEquals(401, afterLogout.getResponseCode());

        TestHttpExchange.removeTestAccount(testEmail);
    }
}