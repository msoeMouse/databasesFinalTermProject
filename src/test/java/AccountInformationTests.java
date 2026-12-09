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
 * Get account information from the endpoint
 */
public class AccountInformationTests {

    /**
     * Fails to get account information when not authenticated
     * @throws IOException if the handler fails
     */
    @Test
    void accountInformationRequiresASession() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/account-information");

        ReviewApp.handleLoadAccountSettings(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Fails to get account information when the CSRF token is invalid
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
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

    /**
     * Fails to get account information when the CSRF token is invalid
     * @throws IOException if the handler fails
     */
    @Test
    void suppliedAccountIdDoesNotAuthorizeAccountModification() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange(
                "id=1&email=attacker%40example.com", "/api/change-account-information");

        ReviewApp.changeAccountInformation(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Fails to delete a review when the CSRF token is invalid
     * @throws IOException if the handler fails
     */
    @Test
    void suppliedAccountIdDoesNotAuthorizeReviewDeletion() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange(
                "accountId=1&menuItem=1&menuDate=2026-11-17", "/api/delete-review");

        ReviewApp.handleDeleteReview(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Authenticates a request with the account-information endpoint
     * @param body the request body to send
     * @param cookie the cookie to send with the request
     * @param csrfToken the CSRF token to send with the request
     * @return the authenticated request
     */
    private static TestHttpExchange authenticatedRequest(
            String body, String cookie, String csrfToken) {
        TestHttpExchange exchange = new TestHttpExchange(body, "/api/account-information");
        exchange.getRequestHeaders().add("Cookie", cookie);
        exchange.getRequestHeaders().add("X-CSRF-Token", csrfToken);
        return exchange;
    }

    /**
     * Authenticates a request with the specified URI
     * @param body the request body to send
     * @param uri the URI to send the request to
     * @param cookie the cookie to send with the request
     * @param csrfToken the CSRF token to send with the request
     * @return the authenticated request
     */
    private static TestHttpExchange authenticatedRequest(
            String body, String uri, String cookie, String csrfToken) {
        TestHttpExchange exchange = new TestHttpExchange(body, uri);
        exchange.getRequestHeaders().add("Cookie", cookie);
        exchange.getRequestHeaders().add("X-CSRF-Token", csrfToken);
        return exchange;
    }

    /**
     * Allows an authenticated user to change their email
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void changeAccountInformationUpdatesEmail() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        String newEmail = TestHttpExchange.generateTestEmail();
        try {
            TestHttpExchange exchange = authenticatedRequest(
                    "id=" + credentials.accountId + "&email=" + newEmail,
                    "/api/change-account-information",
                    credentials.cookie, credentials.csrfToken);
            ReviewApp.changeAccountInformation(exchange);

            assertEquals(200, exchange.getResponseCode(), exchange.responseBody());
            try (Connection conn = ReviewApp.connect();
                 PreparedStatement ps =
                         conn.prepareStatement("SELECT email FROM Account WHERE accountId = ?")) {
                ps.setInt(1, credentials.accountId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(newEmail, rs.getString("email"));
                }
            }
        } finally {
            TestHttpExchange.removeTestAccount(newEmail);
        }
    }

    /**
     * Allows an authenticated user to change their password
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void changeAccountInformationUpdatesPassword() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        try {
            TestHttpExchange exchange = authenticatedRequest(
                    "id=" + credentials.accountId + "&password=newPassword",
                    "/api/change-account-information",
                    credentials.cookie, credentials.csrfToken);
            ReviewApp.changeAccountInformation(exchange);

            assertEquals(200, exchange.getResponseCode(), exchange.responseBody());
            assertTrue(exchange.getResponseHeaders().getFirst("Set-Cookie").contains("Max-Age=0"));
            try (Connection conn = ReviewApp.connect();
                 PreparedStatement ps =
                         conn.prepareStatement("SELECT password FROM Account WHERE accountId = ?")) {
                ps.setInt(1, credentials.accountId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertTrue(rs.getString("password").startsWith("pbkdf2-sha256$"));
                }
            }
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Rejects invalid input when changing account information
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void changeAccountInformationRejectsInvalidInput() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        try {
            TestHttpExchange missingFields = authenticatedRequest(
                    "id=" + credentials.accountId,
                    "/api/change-account-information",
                    credentials.cookie, credentials.csrfToken);
            ReviewApp.changeAccountInformation(missingFields);
            assertEquals(400, missingFields.getResponseCode());

            TestHttpExchange malformedEmail = authenticatedRequest(
                    "id=" + credentials.accountId + "&email=not-an-email",
                    "/api/change-account-information",
                    credentials.cookie, credentials.csrfToken);
            ReviewApp.changeAccountInformation(malformedEmail);
            assertEquals(400, malformedEmail.getResponseCode());

            TestHttpExchange longPassword = authenticatedRequest(
                    "id=" + credentials.accountId + "&password="
                            + "x".repeat(46),
                    "/api/change-account-information",
                    credentials.cookie, credentials.csrfToken);
            ReviewApp.changeAccountInformation(longPassword);
            assertEquals(400, longPassword.getResponseCode());
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Test that deleting an account removes the account and all of its reviews
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void deleteAccountRemovesAccountAndReviews() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        Listing listing = findListing();
        try {
            insertReview(credentials.accountId, listing.menuItemId, listing.menuDate);

            TestHttpExchange exchange = authenticatedRequest(
                    "id=" + credentials.accountId,
                    "/api/delete-account",
                    credentials.cookie, credentials.csrfToken);
            ReviewApp.deleteAccountHandler(exchange);

            assertEquals(200, exchange.getResponseCode(), exchange.responseBody());
            try (Connection conn = ReviewApp.connect();
                 PreparedStatement account =
                         conn.prepareStatement("SELECT accountId FROM Account WHERE accountId = ?");
                 PreparedStatement reviews =
                         conn.prepareStatement("SELECT accountId FROM review WHERE accountId = ?")) {
                account.setInt(1, credentials.accountId);
                reviews.setInt(1, credentials.accountId);
                try (ResultSet accountRows = account.executeQuery();
                     ResultSet reviewRows = reviews.executeQuery()) {
                    assertFalse(accountRows.next());
                    assertFalse(reviewRows.next());
                }
            }
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Test that deleting an account requires authentication
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void deleteAccountRequiresAuthentication() throws IOException, SQLException {
        TestHttpExchange exchange =
                new TestHttpExchange("id=1", "/api/delete-account");
        ReviewApp.deleteAccountHandler(exchange);
        assertEquals(401, exchange.getResponseCode());

        TestHttpExchange.AccountCredentials credentials;
        try {
            credentials = TestHttpExchange.createAccountCredentials();
        } catch (SQLException e) {
            throw new IOException(e);
        }
        try {
            TestHttpExchange invalidCsrf =
                    authenticatedRequest("id=" + credentials.accountId,
                            "/api/delete-account",
                            credentials.cookie, "wrong-csrf");
            ReviewApp.deleteAccountHandler(invalidCsrf);
            assertEquals(403, invalidCsrf.getResponseCode());
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Tests that viewing an accounts reviews requires authentication
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void myReviewsReturnsAuthenticatedUsersReviews() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        Listing listing = findListing();
        try {
            insertReview(credentials.accountId, listing.menuItemId, listing.menuDate);

            TestHttpExchange exchange = authenticatedRequest(
                    "id=" + credentials.accountId,
                    "/api/my-reviews",
                    credentials.cookie, credentials.csrfToken);
            ReviewApp.handleMyReviews(exchange);

            assertEquals(200, exchange.getResponseCode(), exchange.responseBody());
            assertTrue(exchange.responseBody().contains("\"data\":["));
            assertTrue(exchange.responseBody().contains("\"rating\":"));
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Tests that viewing an accounts reviews requires authentication
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void myReviewsRequiresAuthentication() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange(
                "id=1", "/api/my-reviews");
        ReviewApp.handleMyReviews(exchange);
        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Tests that deleting a review requires authentication and ownership of the review
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void deleteReviewSucceedsForAuthenticatedOwner() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        Listing listing = findListing();
        try {
            insertReview(credentials.accountId, listing.menuItemId, listing.menuDate);

            TestHttpExchange exchange = authenticatedRequest(
                    "id=" + credentials.accountId + "&menuItem=" + listing.menuItemId
                            + "&menuDate=" + listing.menuDate,
                    "/api/delete-review",
                    credentials.cookie, credentials.csrfToken);
            ReviewApp.handleDeleteReview(exchange);

            assertEquals(200, exchange.getResponseCode(), exchange.responseBody());
            try (Connection conn = ReviewApp.connect();
                 PreparedStatement ps =
                         conn.prepareStatement("SELECT accountId FROM review WHERE accountId = ? "
                                 + "AND menuItem = ? AND menuDate = ?")) {
                ps.setInt(1, credentials.accountId);
                ps.setInt(2, listing.menuItemId);
                ps.setDate(3, java.sql.Date.valueOf(listing.menuDate));
                try (ResultSet rs = ps.executeQuery()) {
                    assertFalse(rs.next());
                }
            }
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Tests that deleting a review fails when given invalid input
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void deleteReviewRejectsInvalidInput() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        try {
            TestHttpExchange missingDate = authenticatedRequest(
                    "id=" + credentials.accountId + "&menuItem=1",
                    "/api/delete-review",
                    credentials.cookie, credentials.csrfToken);
            ReviewApp.handleDeleteReview(missingDate);
            assertEquals(400, missingDate.getResponseCode());

            TestHttpExchange malformedDate = authenticatedRequest(
                    "id=" + credentials.accountId + "&menuItem=1&menuDate=not-a-date",
                    "/api/delete-review",
                    credentials.cookie, credentials.csrfToken);
            ReviewApp.handleDeleteReview(malformedDate);
            assertEquals(400, malformedDate.getResponseCode());
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Tests that deleting a review requires authentication and ownership of the review
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void deleteReviewRequiresAuthentication() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange(
                "accountId=1&menuItem=1&menuDate=2026-11-17",
                "/api/delete-review");
        ReviewApp.handleDeleteReview(exchange);
        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Runs a query to find a menu item listing in the database to use for review tests
     * @throws SQLException if the database cannot be accessed
     * @return a menu item listing from the database
     */
    private static Listing findListing() throws SQLException {
        try (Connection conn = ReviewApp.connect();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT menuItemId, menuDate FROM cafeteriaMenuListing "
                             + "WHERE menuItemId IS NOT NULL LIMIT 1");
             ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) {
                throw new SQLException("No cafeteria menu listing exists for review tests");
            }
            return new Listing(
                    rs.getInt("menuItemId"),
                    rs.getDate("menuDate").toString());
        }
    }

    /**
     * Add a review without the use of an endpoint, for testing setup
     * @param accountId the account id of the review to add
     * @param menuItemId the menu item id of the review to add
     * @param menuDate the menu date of the review to add
     * @throws SQLException if the database cannot be accessed
     */
    private static void insertReview(
            int accountId, int menuItemId, String menuDate) throws SQLException {
        try (Connection conn = ReviewApp.connect();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO review (accountId, menuItem, menuDate, rating) "
                             + "VALUES (?, ?, ?, ?) "
                             + "ON DUPLICATE KEY UPDATE rating = VALUES(rating)")) {
            ps.setInt(1, accountId);
            ps.setInt(2, menuItemId);
            ps.setDate(3, java.sql.Date.valueOf(menuDate));
            ps.setInt(4, 5);
            ps.executeUpdate();
        }
    }

    private record Listing(int menuItemId, String menuDate) {
    }
}
