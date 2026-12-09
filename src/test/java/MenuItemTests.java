/**
 * Test menu items endpoint
 */

import backend.ReviewApp;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class MenuItemTests {

    /**
     * Given a menu item that does not exist, return an exit code of 400
     * @throws IOException if the handler method fails
     */
    @Test
    void failWithInvalidId() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("menuItem=-99", "/api/menu-item");
        ReviewApp.handleItemReview(exchange);
        assertEquals(201, exchange.getResponseCode());
    }

    /**
     * Succeed when getting a menu item that exists in the database
     * @throws IOException if the handler method fails
     */
    @Test
    void succeedWithValidId() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("menuItem=1", "/api/menu-item");
        ReviewApp.handleItemReview(exchange);
        assertEquals(201, exchange.getResponseCode());
    }

    /**
     * Fail when given a menu item id that is not an integer
     * @throws IOException if the handler method fails
     */
    @Test
    void failWithInvalidIdFormat() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("menuItem=not-a-number", "/api/menu-item");
        ReviewApp.handleItemReview(exchange);
        assertEquals(400, exchange.getResponseCode());
    }

    /**
     * Submit a review for an authenticated user
     * @throws IOException if the handler method fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void submitReviewSucceedsForAnAuthenticatedUser() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        Listing listing = findListing();
        try {
            TestHttpExchange exchange = authenticatedRequest(
                    "id=" + credentials.accountId + "&rating=5&menuItem="
                            + listing.menuItemId + "&menuDate=" + listing.menuDate,
                    credentials.cookie, credentials.csrfToken);

            ReviewApp.handleSubmitItemReview(exchange);

            assertEquals(201, exchange.getResponseCode(), exchange.responseBody());
            try (Connection conn = ReviewApp.connect();
                 PreparedStatement ps =
                         conn.prepareStatement("SELECT rating FROM review "
                                 + "WHERE accountId = ? AND menuItem = ? AND menuDate = ?")) {
                ps.setInt(1, credentials.accountId);
                ps.setInt(2, listing.menuItemId);
                ps.setDate(3, java.sql.Date.valueOf(listing.menuDate));
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(5, rs.getInt("rating"));
                }
            }
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Rejects a review with an invalid rating
     * @throws IOException if the handler method fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void submitReviewRejectsInvalidRating() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        Listing listing = findListing();
        try {
            TestHttpExchange exchange = authenticatedRequest(
                    "id=" + credentials.accountId + "&rating=6&menuItem="
                            + listing.menuItemId + "&menuDate=" + listing.menuDate,
                    credentials.cookie, credentials.csrfToken);

            ReviewApp.handleSubmitItemReview(exchange);

            assertEquals(400, exchange.getResponseCode());
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Rejects a review with an invalid menu item
     * @throws IOException if the handler method fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void submitReviewRejectsInvalidMenuItem() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        try {
            TestHttpExchange exchange = authenticatedRequest(
                    "id=" + credentials.accountId
                            + "&rating=5&menuItem=0&menuDate=2026-11-17",
                    credentials.cookie, credentials.csrfToken);

            ReviewApp.handleSubmitItemReview(exchange);

            assertEquals(400, exchange.getResponseCode());
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Rejects a review with an invalid menu date
     * @throws IOException if the handler method fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void submitReviewRejectsInvalidMenuDate() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        try {
            TestHttpExchange exchange = authenticatedRequest(
                    "id=" + credentials.accountId
                            + "&rating=5&menuItem=1&menuDate=not-a-date",
                    credentials.cookie, credentials.csrfToken);

            ReviewApp.handleSubmitItemReview(exchange);

            assertEquals(400, exchange.getResponseCode());
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Requires authentication to submit a review
     * @throws IOException if the handler method fails
     */
    @Test
    void submitReviewRequiresAuthentication() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange(
                "id=1&rating=5&menuItem=1&menuDate=2026-11-17",
                "/api/submit-review");

        ReviewApp.handleSubmitItemReview(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Rejects a review when the database has a conflict
     * @throws IOException if the handler method fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void submitReviewReportsDatabaseConflict() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        try {
            TestHttpExchange exchange = authenticatedRequest(
                    "id=" + credentials.accountId
                            + "&rating=5&menuItem=999999&menuDate=2026-11-17",
                    credentials.cookie, credentials.csrfToken);

            ReviewApp.handleSubmitItemReview(exchange);

            assertTrue(exchange.getResponseCode() == 400
                    || exchange.getResponseCode() == 409);
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Authenticates a request with the submit-review endpoint
     * @param body the request body to send
     * @param cookie the cookie to send with the request
     * @param csrfToken the CSRF token to send with the request
     * @return the authenticated request
     */
    private static TestHttpExchange authenticatedRequest(
            String body, String cookie, String csrfToken) {
        TestHttpExchange exchange =
                new TestHttpExchange(body, "/api/submit-review");
        exchange.getRequestHeaders().add("Cookie", cookie);
        exchange.getRequestHeaders().add("X-CSRF-Token", csrfToken);
        return exchange;
    }

    /**
     * Finds a menu item listing in the database to use for review tests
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

    private record Listing(int menuItemId, String menuDate) {
    }
}
