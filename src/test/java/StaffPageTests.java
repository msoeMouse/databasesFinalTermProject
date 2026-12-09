/**
 * Tests for pages accessible only to staff
 * Author: Jack Brickl
 */

import backend.ReviewApp;
import com.sun.net.httpserver.Headers;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for all endpoints beginning with /api/staff/
 */
public class StaffPageTests {

    /**
     * Fetch all menu items regardless of date
     * @throws IOException if the handler fails
     */
    @Test
    void authenticatedFetchAllMenuItems() throws IOException, SQLException {
        StaffHttpExchange exchange = new StaffHttpExchange("", "/api/staff/all-menu-items");

        try {
            ReviewApp.handleGetAllMenuItems(exchange);

            assertEquals(200, exchange.getResponseCode(), exchange.responseBody());
        } finally {
            exchange.removeTestAccount();
        }
    }

    /**
     * Fail to fetch menu items when not authenticated
     * @throws IOException if the handler fails
     */
    @Test
    void unauthenticatedCannotFetchAllItems() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/staff/all-menu-items");

        ReviewApp.handleGetAllMenuItems(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Fetch all menus regardless of date
     * @throws IOException if the handler fails
     * @throws SQLException if the staff interactions with the database fail
     */
    @Test
    void authenticatedFetchAllMenus() throws IOException, SQLException {
        StaffHttpExchange exchange = new StaffHttpExchange("", "/api/staff/all-menus");

        try {
            ReviewApp.handleGetMenusFromAllDates(exchange);

            assertEquals(200, exchange.getResponseCode(), exchange.responseBody());
        } finally {
            exchange.removeTestAccount();
        }
    }

    /**
     * Fetch every menu date and item associated with it
     */
    @Test
    void unauthenticatedCannotFetchAllMenus() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/staff/all-menus");

        ReviewApp.handleGetMenusFromAllDates(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Add a menu item when authenticated
     * @throws IOException if the handler fails
     * @throws SQLException if the staff interactions with the database fail
     */
    @Test
    void AddValidMenuItem() throws IOException, SQLException {
        String testName = StaffHttpExchange.generateTestEmail();
        StaffHttpExchange exchange = new StaffHttpExchange(
                "itemName=" + testName + "&itemDescription=test&calories=34", "/api/staff/add-menu-item");

        try {
            ReviewApp.handleAddMenuItem(exchange);

            assertEquals(200, exchange.getResponseCode());

            try (Connection conn = ReviewApp.connect()) {
                String sql = "SELECT menuItemId FROM menuItem WHERE itemName = ?";
                PreparedStatement ps = conn.prepareStatement(sql);
                ps.setString(1, testName);
                ResultSet rs = ps.executeQuery();
                assertTrue(rs.next());
                int menuItemId = rs.getInt(1);

                // Clean up the test menu item
                sql = "DELETE FROM menuItem WHERE menuItemId = ?";
                ps = conn.prepareStatement(sql);
                ps.setInt(1, menuItemId);
                ps.executeUpdate();
            }
        } finally {
            exchange.removeTestAccount();
        }
    }

    /**
     * Fail to add a menu item when a bad body is given
     * @throws IOException if the handler fails
     * @throws SQLException if the staff interactions with the database fail
     */
    @Test
    void AddValidMenuItemBadBody() throws IOException, SQLException {
        StaffHttpExchange exchange = new StaffHttpExchange("itemName=0&itemDescription=0" +
                "&menuItemId=a&calories=-1",
                "/api/staff/add-menu-item");
        try {
            ReviewApp.handleAddMenuItem(exchange);

            assertEquals(400, exchange.getResponseCode());
        } finally {
            exchange.removeTestAccount();
        }
    }

    /**
     * Fail to add a menu item when no JSON body is given
     * @throws IOException if the handler fails
     * @throws SQLException if the staff interactions with the database fail
     */
    @Test
    void AddValidMenuItemNoBody() throws IOException, SQLException {
        StaffHttpExchange exchange = new StaffHttpExchange("", "/api/staff/add-menu-item");

        try {
            ReviewApp.handleAddMenuItem(exchange);

            assertEquals(400, exchange.getResponseCode());
        } finally {
            exchange.removeTestAccount();
        }
    }

    /**
     * Fail to add menu items when not authenticated
     * @throws IOException if the handler fails
     */
    @Test
    void unauthenticatedAddMenuItem() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/staff/add-menu-item");

        ReviewApp.handleAddMenuItem(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Ensure that the add-menu-item endpoint can be connected to
     * @throws IOException if the response code cannot be reached
     * @throws SQLException if the SQL database fails
     */
    @Test
    void authenticatedAddMenuItem() throws IOException, SQLException {
        StaffHttpExchange exchange = new StaffHttpExchange(
                "itemName=TestAddingMenu&itemDescription=b&calories=2", "/api/staff/add-menu-item");

        try {
            ReviewApp.handleAddMenuItem(exchange);

            assertEquals(200, exchange.getResponseCode());

            try (Connection conn = ReviewApp.connect()) {
                String getItem = "SELECT menuItemId FROM menuItem WHERE itemName = ?";
                String deleteItem = "DELETE FROM menuItem WHERE menuItemId = ?";
                PreparedStatement psGet = conn.prepareStatement(getItem);

                psGet.setString(1, "TestAddingMenu");
                ResultSet rs = psGet.executeQuery();
                rs.next();

                PreparedStatement psDelete = conn.prepareStatement(deleteItem);
                psDelete.setInt(1, rs.getInt(1));
                psDelete.executeUpdate();
            }
        } finally {
            exchange.removeTestAccount();
        }
    }

    /**
     * Fail to add a menu when no request body is given
     * @throws IOException if the handler fails
     * @throws SQLException if the staff interactions with the database fail
     */
    @Test
    void addMenuNoBody() throws IOException, SQLException {
        StaffHttpExchange exchange = new StaffHttpExchange("", "/api/staff/add-menus");

        try {
            ReviewApp.handleAddMenuListing(exchange);

            assertEquals(404, exchange.getResponseCode());
        } finally {
            exchange.removeTestAccount();
        }
    }

    /**
     * Fail to add menu when not authenticated
     * @throws IOException if the handler fails
     */
    @Test
    void unauthenticatedAddMenu() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/staff/add-menu");

        ReviewApp.handleAddMenuListing(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    @Test
    void authenticatedAddMenuListing() throws IOException, SQLException {
        StaffHttpExchange exchange = new StaffHttpExchange(
                "menuItemId=1&menuDate=2026-12-31&mealPeriodName=Lunch",
                "/api/staff/add-menu");
        try {
            ReviewApp.handleAddMenuListing(exchange);
            assertTrue(exchange.getResponseCode() == 200
                    || exchange.getResponseCode() == 409);
        } finally {
            exchange.removeTestAccount();
            try (Connection conn = ReviewApp.connect();
                 PreparedStatement ps = conn.prepareStatement(
                         "DELETE FROM cafeteriaMenuListing "
                                 + "WHERE menuItemId = 1 AND menuDate = ?")) {
                ps.setDate(1, java.sql.Date.valueOf("2026-12-31"));
                ps.executeUpdate();
            }
        }
    }

    /**
     * Fail this request when no request body is given
     * @throws IOException if the handler fails
     * @throws SQLException if the staff interactions with the database fail
     */
    @Test
    void deleteMenuItemNoBody() throws IOException, SQLException {
        StaffHttpExchange exchange = new StaffHttpExchange("", "/api/staff/delete-menu-item");

        try {
            ReviewApp.handleDeleteMenuListing(exchange);

            assertEquals(404, exchange.getResponseCode());
        } finally {
            exchange.removeTestAccount();
        }
    }

    /**
     * Fail to delete menu items when not authenticated
     * @throws IOException if the handler fails
     */
    @Test
    void unauthenticatedDeleteMenuItem() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/staff/delete-menu-item");

        ReviewApp.handleDeleteMenuItem(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Fail to add menu when not authenticated
     * @throws IOException if the handler fails
     */
    @Test
    void unauthenticatedDeleteMenu() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/staff/delete-menu-on-date");

        ReviewApp.handleDeleteMenuListing(exchange);

        assertEquals(401, exchange.getResponseCode());
    }

    /**
     * Fail to add menu when given bad request body
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void addMenuRejectsInvalidInput() throws IOException, SQLException {
        StaffHttpExchange exchange = new StaffHttpExchange(
                "menuItemId=0&menuDate=not-a-date&mealPeriodName=Lunch",
                "/api/staff/add-menu");
        try {
            ReviewApp.handleAddMenuListing(exchange);
            assertEquals(400, exchange.getResponseCode());
        } finally {
            exchange.removeTestAccount();
        }
    }

    /**
     * Succeeds in deleting a menu item when authenticated
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void authenticatedDeleteMenuItemSucceeds() throws IOException, SQLException {
        int menuItemId;
        try (Connection conn = ReviewApp.connect();
             PreparedStatement insert = conn.prepareStatement(
                     "INSERT INTO menuItem (itemName, itemDescription, calories) "
                             + "VALUES (?, ?, ?)",
                     java.sql.Statement.RETURN_GENERATED_KEYS)) {
            insert.setString(1, "TestDeleteItem-" + java.util.UUID.randomUUID());
            insert.setString(2, "Temporary test item");
            insert.setInt(3, 1);
            insert.executeUpdate();
            try (ResultSet keys = insert.getGeneratedKeys()) {
                assertTrue(keys.next());
                menuItemId = keys.getInt(1);
            }
        }

        StaffHttpExchange exchange = new StaffHttpExchange(
                "menuItem=" + menuItemId, "/api/staff/delete-menu-item");
        try {
            ReviewApp.handleDeleteMenuItem(exchange);
            assertEquals(200, exchange.getResponseCode(), exchange.responseBody());
        } finally {
            exchange.removeTestAccount();
        }
    }

    /**
     * Succeeds in deleting a menu listing when authenticated
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void authenticatedDeleteMenuSucceeds() throws IOException, SQLException {
        int menuItemId;
        try (Connection conn = ReviewApp.connect();
             PreparedStatement insertItem = conn.prepareStatement(
                     "INSERT INTO menuItem (itemName, itemDescription, calories) "
                             + "VALUES (?, ?, ?)",
                     java.sql.Statement.RETURN_GENERATED_KEYS)) {
            insertItem.setString(1, "TestDeleteMenu-" + java.util.UUID.randomUUID());
            insertItem.setString(2, "Temporary test item");
            insertItem.setInt(3, 1);
            insertItem.executeUpdate();
            try (ResultSet keys = insertItem.getGeneratedKeys()) {
                assertTrue(keys.next());
                menuItemId = keys.getInt(1);
            }
        }

        try (Connection conn = ReviewApp.connect();
             PreparedStatement insertListing = conn.prepareStatement(
                     "INSERT INTO cafeteriaMenuListing "
                             + "(menuItemId, menuDate, mealPeriodName) VALUES (?, ?, ?)")) {
            insertListing.setInt(1, menuItemId);
            insertListing.setDate(2, java.sql.Date.valueOf("2026-12-30"));
            insertListing.setString(3, "Lunch");
            insertListing.executeUpdate();
        }

        StaffHttpExchange exchange = new StaffHttpExchange(
                "menuItem=" + menuItemId + "&menuDate=2026-12-30",
                "/api/staff/delete-menu-on-date");
        try {
            ReviewApp.handleDeleteMenuListing(exchange);
            assertEquals(200, exchange.getResponseCode(), exchange.responseBody());
        } finally {
            exchange.removeTestAccount();
            try (Connection conn = ReviewApp.connect();
                 PreparedStatement deleteItem =
                         conn.prepareStatement("DELETE FROM menuItem WHERE menuItemId = ?")) {
                deleteItem.setInt(1, menuItemId);
                deleteItem.executeUpdate();
            }
        }
    }

    /**
     * Fail to delete menu items when not authenticated
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void deleteOperationsRejectInvalidInput() throws IOException, SQLException {
        StaffHttpExchange itemExchange = new StaffHttpExchange(
                "menuItem=0", "/api/staff/delete-menu-item");
        StaffHttpExchange listingExchange = new StaffHttpExchange(
                "menuItem=0&menuDate=not-a-date",
                "/api/staff/delete-menu-on-date");
        try {
            ReviewApp.handleDeleteMenuItem(itemExchange);
            ReviewApp.handleDeleteMenuListing(listingExchange);
            assertEquals(400, itemExchange.getResponseCode());
            assertEquals(400, listingExchange.getResponseCode());
        } finally {
            itemExchange.removeTestAccount();
            listingExchange.removeTestAccount();
        }
    }

    /**
     * Fails to delete menu items when not authenticated
     * @throws IOException if the handler fails
     * @throws SQLException if the database cannot be accessed
     */
    @Test
    void nonStaffCannotMutateMenuData() throws IOException, SQLException {
        TestHttpExchange.AccountCredentials credentials =
                TestHttpExchange.createAccountCredentials();
        try {
            TestHttpExchange addItem = new TestHttpExchange(
                    "id=" + credentials.accountId
                            + "&itemName=Forbidden&itemDescription=test&calories=1",
                    "/api/staff/add-menu-item");
            addItem.getRequestHeaders().add("Cookie", credentials.cookie);
            addItem.getRequestHeaders().add("X-CSRF-Token", credentials.csrfToken);
            ReviewApp.handleAddMenuItem(addItem);
            assertEquals(403, addItem.getResponseCode());
        } finally {
            TestHttpExchange.removeTestAccount(credentials.email);
        }
    }

    /**
     * Variant of TestHttpExchange with the correct request headers to authenticate
     * it as a staff member
     */
    private static class StaffHttpExchange extends TestHttpExchange {
        private final Headers staffRequestHeaders = new Headers();
        private final String testEmail;

        public StaffHttpExchange(String requestBody, String uri) throws IOException, SQLException {
            this(requestBody, uri, createStaffCredentials());
        }

        private StaffHttpExchange(
                String requestBody, String uri, StaffCredentials credentials) {
            super(withAccountId(requestBody, credentials.accountId), uri);
            this.testEmail = credentials.email;
            staffRequestHeaders.add("Cookie", credentials.cookie);
            staffRequestHeaders.add("X-CSRF-Token", credentials.csrfToken);
        }

        @Override
        public Headers getRequestHeaders() {
            return staffRequestHeaders;
        }

        private void removeTestAccount() throws SQLException {
            TestHttpExchange.removeTestAccount(testEmail);
        }

        /**
         * Creates the staff credentials of a mock account
         * @return staff credentials to use in the test
         * @throws IOException if the response codes cannot be sent
         * @throws SQLException if the test cannot connect to the database
         */
        private static StaffCredentials createStaffCredentials() throws IOException, SQLException {
            String email = TestHttpExchange.generateTestEmail();
            boolean accountCreated = false;
            try {
                TestHttpExchange signup = new TestHttpExchange(
                        "email=" + email + "&password=test123", "/api/signup");
                ReviewApp.handleSignup(signup);
                if (signup.getResponseCode() != 201) {
                    throw new IOException("Unable to create staff test account: "
                            + signup.responseBody());
                }
                accountCreated = true;

                try (Connection conn = ReviewApp.connect();
                     PreparedStatement ps = conn.prepareStatement(
                             "UPDATE Account SET isStaff = TRUE WHERE email = ?")) {
                    ps.setString(1, email);
                    if (ps.executeUpdate() != 1) {
                        throw new SQLException("Unable to grant staff access to test account");
                    }
                }

                TestHttpExchange login = new TestHttpExchange(
                        "email=" + email + "&password=test123", "/api/login");
                ReviewApp.handleLogin(login);
                if (login.getResponseCode() != 200) {
                    throw new IOException("Unable to log in staff test account: "
                            + login.responseBody());
                }

                Matcher accountIdMatcher = Pattern.compile("\"accountId\":(\\d+)")
                        .matcher(login.responseBody());
                Matcher csrfMatcher = Pattern.compile("\"csrfToken\":\"([^\"]+)\"")
                        .matcher(login.responseBody());
                String setCookie = login.getResponseHeaders().getFirst("Set-Cookie");
                if (!accountIdMatcher.find() || !csrfMatcher.find() || setCookie == null) {
                    throw new IOException("Staff test login did not return session credentials");
                }
                int accountId = Integer.parseInt(accountIdMatcher.group(1));
                String cookie = setCookie.split(";", 2)[0];
                String csrfToken = csrfMatcher.group(1);
                return new StaffCredentials(email, accountId, cookie, csrfToken);
            } catch (IOException | SQLException | RuntimeException e) {
                if (accountCreated) {
                    try {
                        TestHttpExchange.removeTestAccount(email);
                    } catch (SQLException cleanupError) {
                        e.addSuppressed(cleanupError);
                    }
                }
                throw e;
            }
        }

        private static String withAccountId(String requestBody, int accountId) {
            String body = requestBody == null ? "" : requestBody;
            return body + (body.isEmpty() ? "" : "&") + "id=" + accountId;
        }
    }

    /**
     * Holds the credentials of a staff member
     */
    private static class StaffCredentials {
        private final String email;
        private final int accountId;
        private final String cookie;
        private final String csrfToken;

        private StaffCredentials(String email, int accountId, String cookie, String csrfToken) {
            this.email = email;
            this.accountId = accountId;
            this.cookie = cookie;
            this.csrfToken = csrfToken;
        }
    }
}
