package backend;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.*;
import java.time.DateTimeException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * HTTP API and JDBC operations for the cafeteria review application.
 */
public class ReviewApp {
    private static final String FRONTEND_DIR = envOr("FRONTEND_DIR", "frontend");
    private static final String SESSION_COOKIE = "cafeteria_session";
    private static final String PASSWORD_HASH_PREFIX = "pbkdf2-sha256";
    private static final int PASSWORD_HASH_ITERATIONS = 600_000;
    private static final int PASSWORD_SALT_BYTES = 16;
    private static final int PASSWORD_HASH_BITS = 256;
    private static final long SESSION_LIFETIME_MILLIS = 30 * 60 * 1000L;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Map<String, Session> SESSIONS = new ConcurrentHashMap<>();

    /**
     * A session represents when a user is logged in. This keeps track of the account
     * they've logged in as, while being secure on the network
     */
    private static final class Session {
        private final int accountId;
        private final String csrfToken;
        private final long expiresAt;

        private Session(int accountId, String csrfToken, long expiresAt) {
            this.accountId = accountId;
            this.csrfToken = csrfToken;
            this.expiresAt = expiresAt;
        }
    }

    /**
     * Session credentials verify that a user is using the system legitimately
     */
    private static final class SessionCredentials {
        private final String sessionToken;
        private final String csrfToken;

        private SessionCredentials(String sessionToken, String csrfToken) {
            this.sessionToken = sessionToken;
            this.csrfToken = csrfToken;
        }
    }

    /**
     * Requests need to be verified with a form and accountId to prevent outside interference
     */
    private static final class AuthenticatedAccountRequest {
        private final int accountId;
        private final Map<String, String> form;

        private AuthenticatedAccountRequest(int accountId, Map<String, String> form) {
            this.accountId = accountId;
            this.form = form;
        }
    }

    private static final class AllergenRecord {
        private final int id;
        private final String name;

        private AllergenRecord(int id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final class MenuItemRecord {
        private final int id;
        private final String name;
        private final String description;
        private final int calories;
        private final List<AllergenRecord> allergens = new ArrayList<>();

        private MenuItemRecord(int id, String name, String description, int calories) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.calories = calories;
        }
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(envOr("HTTP_PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/api/login", ReviewApp::handleLogin);
        server.createContext("/api/logout", ReviewApp::handleLogout);
        server.createContext("/api/signup", ReviewApp::handleSignup);
        server.createContext("/api/menu", ReviewApp::handleMenu);
        server.createContext("/api/allergens", ReviewApp::handleAllergens);
        server.createContext("/api/menu-item", ReviewApp::handleItemReview);
        server.createContext("/api/submit-review", ReviewApp::handleSubmitItemReview);
        server.createContext("/api/account-information", ReviewApp::handleLoadAccountSettings);
        server.createContext("/api/change-account-information", ReviewApp::changeAccountInformation);
        server.createContext("/api/delete-account", ReviewApp::deleteAccountHandler);
        server.createContext("/api/my-reviews", ReviewApp::handleMyReviews);
        server.createContext("/api/delete-review", ReviewApp::handleDeleteReview);
        //staff endpoints
        server.createContext("/api/staff/all-menu-items", ReviewApp::handleGetAllMenuItems);
        server.createContext("/api/staff/all-menus", ReviewApp::handleGetMenusFromAllDates);
        server.createContext("/api/staff/add-menu-item", ReviewApp::handleAddMenuItem);
        server.createContext("/api/staff/add-menu", ReviewApp::handleAddMenuListing);
        server.createContext("/api/staff/delete-menu-item", ReviewApp::handleDeleteMenuItem);
        server.createContext("/api/staff/delete-menu-on-date", ReviewApp::handleDeleteMenuListing);
        server.createContext("/", ReviewApp::handleFrontend);
        server.start();
        System.out.println("Application running at http://localhost:" + port);
    }

    /**
     * Creates a connection to database. Reused from Homework 9
     * @return a connection manager
     * @throws SQLException if connection fails
     */
    public static Connection connect() throws SQLException {
        String host = envOr("DB_HOST", "localhost");
        String port = envOr("DB_PORT", "3306");
        String db = envOr("DB_NAME", "cafeteriareviewdb");
        String url = "jdbc:mysql://" + host + ":" + port + "/" + db;
        String password = System.getenv("DB_PASSWORD");
        if (password == null) {
            throw new SQLException("DB_PASSWORD environment variable is required");
        }
        return DriverManager.getConnection(url, envOr("DB_USER", "cafeteria_app"), password);
    }

    static String envOr(String name, String fallback) {
        String v = System.getenv(name);
        return v == null ? fallback : v;
    }

    /**
     * Adds a user to the program if valid
     * @param conn connection to MySQL database
     * @param email user submitted email, which must be unique
     * @param password user submitted password
     * @throws SQLException on a duplicate user
     */
    static void addUser(Connection conn, String email, String password) throws SQLException {
        String sql = "INSERT INTO Account (email, password) VALUES (?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            ps.setString(2, hashPassword(password));
            ps.executeUpdate();
        }
    }

    /**
     * A query that checks for an existing account. Acts as "logging in" to the website
     * @param conn connection to MySQL database
     * @param email email of the account
     * @param password password of the user. Is not unique
     * @return the id of the existing user in the database, or -1 if this cannot be found
     * @throws SQLException if the connection or prepared statement fails
     */
    static int login(Connection conn, String email, String password) throws SQLException {
        String sql = "SELECT accountId, password FROM Account WHERE email = ?";
        int accountId;
        String storedPassword;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return -1;
                }

                accountId = rs.getInt("accountId");
                storedPassword = rs.getString("password");
            }
        }
        if (verifyPassword(password, storedPassword)) {
            return accountId;
        }

        if (!storedPassword.startsWith(PASSWORD_HASH_PREFIX)
                && MessageDigest.isEqual(
                password.getBytes(StandardCharsets.UTF_8),
                storedPassword.getBytes(StandardCharsets.UTF_8))) {
            try (PreparedStatement update = conn.prepareStatement(
                    "UPDATE Account SET password = ? WHERE accountId = ?")) {
                update.setString(1, hashPassword(password));
                update.setInt(2, accountId);
                update.executeUpdate();
            }
            return accountId;
        }
        return -1;
    }

    public static boolean isValidUserPassword(String password) {
        return !isBlank(password) && password.length() <= 45;
    }

    /**
     * Inverse of login: Get an account from an ID
     * @param conn connection to MySQL database
     * @param id internal id of the user in the database
     * @return an object with the email and staff status of the user
     * @throws SQLException if the connection or prepared statement fails
     */
    static Object[] getAccountFromId(Connection conn, int id) throws SQLException {
        String sql = "SELECT email, isStaff FROM Account WHERE accountId = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new Object[] {
                            rs.getString(1),
                            rs.getBoolean(2)
                    };
                }
            }
        }
        return null;
    }

    /**
     * Take the user's id and submit a review for a select menu item under their name
     * @param conn connection to MySQL database
     * @param userId get this from the logged-in user
     * @param menuItem get this from the selected menu item
     * @param menuDate get this from the selected menu item
     * @param rating get this from the front-end menu
     * @throws SQLException if the connection or review is faulty
     */
    static void submitReview(Connection conn, int userId, int menuItem, Date menuDate, int rating)
    throws SQLException {
        String sql = "INSERT INTO review (accountId, menuItem, menuDate, rating) VALUES (?, ?, ?, ?) " +
                "ON DUPLICATE KEY UPDATE rating = VALUES(rating)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            conn.setAutoCommit(false);
            ps.setInt(1, userId);
            ps.setInt(2, menuItem);
            ps.setDate(3, menuDate);
            ps.setInt(4, rating);

            ps.executeUpdate();
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    /**
     * Update the username of an account
     * @param conn Connection to the database
     * @param userId user to edit
     * @param email change to this email
     * @throws SQLException if the connection or review is faulty
     */
    private static void editUsername(Connection conn, int userId, String email)
    throws SQLException {
        String sql = "UPDATE account SET email = ? WHERE accountId = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            ps.setInt(2, userId);

            ps.execute();
        }
    }

    /**
     * Update the password of an account
     * @param conn Connection to the database
     * @param userId user to edit
     * @param password change to this password
     * @throws SQLException if the connection or review is faulty
     */
    private static void editPassword(Connection conn, int userId, String password)
            throws SQLException {
        String sql = "UPDATE account SET password = ? WHERE accountId = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, hashPassword(password));
            ps.setInt(2, userId);

            ps.execute();
        }
    }

    /**
     * Update account information
     * @param conn Connection to the database
     * @param userId id of the account to modify
     * @param email to replace the current email with
     * @param password to replace the current password with
     * @throws SQLException if the connection is faulty
     */
    private static void updateAccount(Connection conn, int userId, String email, String password)
            throws SQLException {
        conn.setAutoCommit(false);
        try {
            if (!isBlank(email)) {
                editUsername(conn, userId, email);
            }
            if (!isBlank(password)) {
                editPassword(conn, userId, password);
            }
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    /**
     * Get all the reviews from one user
     * @param conn Connection to the database
     * @param userId id of the user to get reviews from
     * @return A list of review objects
     * @throws SQLException if the connection is faulty
     */
    private static List<Object[]> getUserReviews(Connection conn, int userId) throws SQLException {
        List<Object[]> rows = new ArrayList<>();
        String sql =
                "WITH user_reviews AS (" +
                " SELECT r.accountId, r.menuItem, r.menuDate, r.rating " +
                " FROM review r WHERE r.accountId = ?" +
                "), item_averages AS (" +
                " SELECT menuItem, AVG(rating) averageRating " +
                " FROM review GROUP BY menuItem" +
                ") " +
                "SELECT ur.menuItem, m.itemName, ur.menuDate, ur.rating, ia.averageRating " +
                "FROM user_reviews ur " +
                "JOIN menuItem m ON m.menuItemId = ur.menuItem " +
                "JOIN item_averages ia ON ia.menuItem = ur.menuItem " +
                "ORDER BY ur.menuDate DESC, ur.menuItem";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new Object[] {
                            rs.getInt("menuItem"),
                            rs.getString("itemName"),
                            rs.getDate("menuDate").toString(),
                            rs.getInt("rating"),
                            rs.getDouble("averageRating")
                    });
                }
            }
        }
        return rows;
    }

    /**
     * Delete a user review
     * @param conn Connection to the database
     * @param userId id of the account that made the review
     * @param menuItemId id of the menu item that was reviewed
     * @param menuDate time the menu item was review
     * @throws SQLException if the connection is faulty
     */
    private static void deleteReview(Connection conn, int userId, int menuItemId, Date menuDate)
    throws SQLException {
        String sql = "DELETE FROM review WHERE accountId = ? AND menuItem = ? AND menuDate = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, menuItemId);
            ps.setDate(3, menuDate);
            ps.execute();
        }
    }

    /**
     * Handle requests to log into an account with an email and password
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleLogin(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/login")) {
            return;
        }
        Map<String, String> form = readForm(exchange);
        String email = form.get("email");
        String password = form.get("password");
        if (isBlank(email) || !isValidUserPassword(password)) {
            sendJson(exchange, 400, "{\"error\":\"Email and password are required\"}");
            return;
        }

        try (Connection conn = connect()) {
            int accountId = login(conn, email, password);
            if (accountId == -1) {
                sendJson(exchange, 401, "{\"error\":\"Invalid email or password\"}");
            } else {
                String previousToken = getSessionToken(exchange);
                if (previousToken != null) {
                    SESSIONS.remove(previousToken);
                }
                SessionCredentials credentials = createSession(accountId);
                exchange.getResponseHeaders().add("Set-Cookie", sessionCookie(credentials.sessionToken));
                sendJson(exchange, 200, "{\"accountId\":" + accountId
                        + ",\"csrfToken\":" + jsonString(credentials.csrfToken) + "}");
            }
        } catch (SQLException e) {
            System.err.println("Login request failed: " + e.getMessage());
            sendJson(exchange, 500, "{\"error\":\"Unable to complete login\"}");
        }
    }

    /**
     * Handle requests to add an account
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleSignup(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/signup")) {
            return;
        }
        Map<String, String> form = readForm(exchange);
        String email = form.get("email");
        String password = form.get("password");
        if (!isValidEmail(email) || !isValidUserPassword(password)) {
            sendJson(exchange, 400,
                    "{\"error\":\"Use a valid email and a password of 1 to 45 characters\"}");
            return;
        }

        try (Connection conn = connect()) {
            addUser(conn, email, password);
            sendJson(exchange, 201, "{\"message\":\"Account created\"}");
        } catch (SQLException e) {
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                sendJson(exchange, 409, "{\"error\":\"An account with that email already exists\"}");
            } else {
                System.err.println("Signup request failed: " + e.getMessage());
                sendJson(exchange, 500, "{\"error\":\"Unable to create account\"}");
            }
        }
    }

    public static void handleLogout(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/logout")) {
            return;
        }
        String token = getSessionToken(exchange);
        if (requireAuthenticated(exchange) == null) {
            return;
        }
        SESSIONS.remove(token);
        exchange.getResponseHeaders().add("Set-Cookie", expiredSessionCookie());
        sendJson(exchange, 200, "{\"message\":\"Logged out\"}");
    }

    /**
     * On a specific date, return the whole menu as an array
     * @param conn Connection to database
     * @param date Date to filter by
     * @param allergenFilter filter out an allergen
     * @return an array list containing each menu item served on a date
     * @throws SQLException should the query not execute correctly
     */
    static List<Object[]> getMenuFromDate(Connection conn, Date date, String allergenFilter) throws SQLException {
        List<Object[]> rows = new ArrayList<>();
        String itemSql = "SELECT m.menuItemId, m.itemName, m.itemDescription, m.calories " +
                "FROM cafeteriaMenuListing ml " +
                "JOIN menuItem m ON m.menuItemId = ml.menuItemId " +
                "WHERE ml.menuDate = ?" +
                (isBlank(allergenFilter) ? "" : " AND m.menuItemId NOT IN (" +
                "SELECT mia.menuItemId FROM menuitemallergen mia " +
                "JOIN allergen a ON a.allergenid = mia.allergenid " +
                "AND a.allergentype = ?)");
        String allergenSql = "SELECT a.allergenType FROM allergen a JOIN menuitemallergen m ON " +
                "m.allergenId = a.allergenId WHERE m.menuItemId = ?";
        try (PreparedStatement ps = conn.prepareStatement(itemSql)) {
            ps.setDate(1, date);
            if (!isBlank(allergenFilter)) {
                ps.setString(2, allergenFilter);
            }
            //now add a row
            try(ResultSet rs = ps.executeQuery()) {
                while(rs.next()) {

                    List<String> allergens = new ArrayList<>();

                    try (PreparedStatement aps = conn.prepareStatement(allergenSql)) {
                        aps.setInt(1, rs.getInt(1));
                        ResultSet ars = aps.executeQuery();
                        while (ars.next()) {
                            allergens.add(ars.getString(1));
                        }
                    }

                    Object[] columns = {
                            rs.getInt(1),
                            rs.getString(2),
                            rs.getString(3),
                            rs.getInt(4),
                            allergens
                    };
                    rows.add(columns);
                }
            }
        }
        return rows;
    }

    /**
     * Return the names of all allergens in the database.
     * @param conn connection to the database
     * @return allergen names in alphabetical order
     * @throws SQLException if the query fails
     */
    static List<String> getAllergenNames(Connection conn) throws SQLException {
        List<String> names = new ArrayList<>();
        String sql = "WITH mostUsedAllergen AS (SELECT a.allergenType, COUNT(mia.allergenId) " +
                "AS count FROM allergen a JOIN menuItemAllergen mia ON a.allergenId = " +
                "mia.allergenId GROUP BY allergenType) SELECT DISTINCT a.allergenType " +
                "FROM allergen a JOIN mostUsedAllergen mua ON a.allergenType = mua.allergenType " +
                "GROUP BY allergenType ORDER BY mua.count";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                names.add(rs.getString(1));
            }
        }
        return names;
    }

    /**
     * Handles HTTP requests to get a list of allergens
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleAllergens(HttpExchange exchange) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }

        try (Connection conn = connect()) {
            List<String> allergens = getAllergenNames(conn);
            StringBuilder json = new StringBuilder("{\"data\":[");
            for (int i = 0; i < allergens.size(); i++) {
                if (i > 0) {
                    json.append(',');
                }
                json.append(jsonString(allergens.get(i)));
            }
            json.append("]}");
            sendJson(exchange, 200, json.toString());
        } catch (SQLException e) {
            System.err.println("Allergen request failed: " + e.getMessage());
            sendJson(exchange, 500, "{\"error\":\"Unable to get allergens\"}");
        }
    }

    /**
     * When loading the page for the cafeteria menu, use a call to list the entire menu
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleMenu(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/menu")) {
            return;
        }
        Map<String, String> form = readForm(exchange);
        //https://stackoverflow.com/questions/530012/how-to-convert-java-util-date-to-java-sql-date
        java.sql.Date sqlDate = java.sql.Date.valueOf(java.time.LocalDate.now());
        if (!isBlank(form.get("date"))) {
            try {
                sqlDate = java.sql.Date.valueOf(form.get("date"));
            } catch (IllegalArgumentException e) {
                sendJson(exchange, 400, "{\"error\":\"Date must use YYYY-MM-DD format\"}");
                return;
            }
        }

        try (Connection conn = connect()) {
            String toSend = menuToJson(getMenuFromDate(conn, sqlDate, form.get("allergen")));
            sendJson(exchange, 201, toSend);
        } catch (SQLException e) {
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                sendJson(exchange, 409, "{\"error\":\"Conflict in database information\"}");
            } else {
                System.err.println("Menu request failed: " + e.getMessage());
                sendJson(exchange, 500, "{\"error\":\"Unable to get menu from this date\"}");
            }
        }
    }

    /**
     * Convert an item on the menu screen to json
     * @param menu item in the object list
     * @return a JSON string
     */
    static String menuToJson(List<Object[]> menu) {
        StringBuilder json = new StringBuilder("{\"data\":[");
        for (int i = 0; i < menu.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            Object[] item = menu.get(i);
            json.append("{\"itemId\":").append(jsonString(item[0]))
                    .append(",\"itemName\":").append(jsonString(item[1]))
                    .append(",\"itemDescription\":").append(jsonString(item[2]))
                    .append(",\"calories\":").append(item[3]);
            if (item.length > 4) {
                json.append(",\"allergies\":").append(jsonString(item[4]));
            }
            json.append('}');
        }
        json.append("]}");
        return json.toString();
    }

    /**
     * Convert an object into a jsonString
     * @param value object to convert
     * @return string to output
     */
    private static String jsonString(Object value) {
        if (value == null) {
            return "null";
        }
        String text = value.toString();
        StringBuilder escaped = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"': escaped.append("\\\""); break;
                case '\\': escaped.append("\\\\"); break;
                case '\b': escaped.append("\\b"); break;
                case '\f': escaped.append("\\f"); break;
                case '\n': escaped.append("\\n"); break;
                case '\r': escaped.append("\\r"); break;
                case '\t': escaped.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) c));
                    } else {
                        escaped.append(c);
                    }
                }
        }
        return escaped.append('"').toString();
    }

    /**
     * Get a menu item from an id
     * @param conn Connection to database
     * @param id menu item id from the database
     * @return an array list containing each menu item served on a date
     * @throws SQLException should the query not execute correctly
     */
    static List<Object[]> getMenuItem(Connection conn, int id) throws SQLException {
        List<Object[]> rows = new ArrayList<>();
        String sql = "SELECT menuItemId, itemName, itemDescription, calories " +
                "FROM menuItem " +
                "WHERE menuItemId = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            //now add a row
            try(ResultSet rs = ps.executeQuery()) {
                while(rs.next()) {
                    Object[] columns = {
                            rs.getInt(1),
                            rs.getString(2),
                            rs.getString(3),
                            rs.getInt(4)
                    };
                    rows.add(columns);
                }
            }
        }
        return rows;
    }

    /**
     * Get the menu item information on screen
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleItemReview(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/menu-item")) {
            return;
        }
        Map<String, String> form = readForm(exchange);

        try (Connection conn = connect()) {
            int id = Integer.parseInt(form.get("menuItem"));
            String toSend = menuToJson(getMenuItem(conn, id));
            sendJson(exchange, 201, toSend);
        } catch (NumberFormatException e) {
            sendJson(exchange, 400, "{\"error\":\"Valid menu item id is required\"}");
        } catch (SQLException e) {
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                sendJson(exchange, 409, "{\"error\":\"Conflict in database information\"}");
            } else {
                System.err.println("Menu request failed: " + e.getMessage());
                sendJson(exchange, 500, "{\"error\":\"Unable to get menu item\"}");
            }
        }
    }

    /**
     * Allows frontend to submit to backend
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    private static void handleSubmitItemReview(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/submit-review")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null) {
            return;
        }
        Map<String, String> form = request.form;
        int rating;
        int menuItem;
        Date menuDate;
        String menuDateValue = form.get("menuDate");
        if (menuDateValue == null || menuDateValue.isBlank()) {
            sendJson(exchange, 400, "{\"error\":\"Valid review information is required\"}");
            return;
        }
        try {
            rating = Integer.parseInt(form.get("rating"));
            menuItem = Integer.parseInt(form.get("menuItem"));
            menuDate = Date.valueOf(menuDateValue);
            if (rating < 1 || rating > 5 || menuItem <= 0) {
                sendJson(exchange, 400, "{\"error\":\"Valid rating and menu item are required\"}");
                return;
            }
        } catch (IllegalArgumentException | DateTimeException e) {
            sendJson(exchange, 400, "{\"error\":\"Valid review information is required\"}");
            return;
        }

        try (Connection conn = connect()) {
            submitReview(conn, request.accountId, menuItem, menuDate, rating);
            sendJson(exchange, 201,  "{\"message\":\"Review submitted\"}");
        } catch (SQLException e) {
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                sendJson(exchange, 409, "{\"error\":\"Conflict in database information\"}");
            } else {
                System.err.println("Menu request failed: " + e.getMessage());
                sendJson(exchange, 500, "{\"error\":\"Unable to submit review\"}");
            }
        }
    }

    /**
     * Return the authenticated account's settings information.
     * @param exchange Exchange of information over Http
     * @throws IOException if the connection fails
     */
    public static void handleLoadAccountSettings(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/account-information")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null) {
            return;
        }

        try (Connection conn = connect()) {
            Object[] getAccount = getAccountFromId(conn, request.accountId);
            if (getAccount == null) {
                sendJson(exchange, 401, "{\"error\":\"Session account no longer exists\"}");
                return;
            }
            String toSend = "{\"email\": " + jsonString(getAccount[0]) +
                    ", \"isStaff\": " + getAccount[1] +
                    "}";
            sendJson(exchange, 200, toSend);
        } catch (SQLException e) {
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                sendJson(exchange, 409, "{\"error\":\"Conflict in database information\"}");
            } else {
                System.err.println("Request for account settings failed: " + e.getMessage());
                sendJson(exchange, 500, "{\"error\":\"Unable to get account information\"}");
            }
        }
    }

    /**
     * Modify account information
     * @param exchange Exchange of information over Http
     * @throws IOException if the connection fails
     */
    public static void changeAccountInformation(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/change-account-information")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null) {
            return;
        }
        Map<String, String> form = request.form;
        String email = form.get("email");
        String password = form.get("password");
        if (isBlank(email) && isBlank(password)) {
            sendJson(exchange, 400, "{\"error\":\"Email or password is required\"}");
            return;
        }
        if (!isBlank(email) && !isValidEmail(email)) {
            sendJson(exchange, 400, "{\"error\":\"A valid email is required\"}");
            return;
        }
        if (!isBlank(password) && !isValidUserPassword(password)) {
            sendJson(exchange, 400, "{\"error\":\"Password must be 1 to 45 characters\"}");
            return;
        }
        try (Connection conn = connect()) {
            updateAccount(conn, request.accountId, email, password);
            if (!isBlank(password)) {
                SESSIONS.entrySet().removeIf(
                        entry -> entry.getValue().accountId == request.accountId);
                exchange.getResponseHeaders().add("Set-Cookie", expiredSessionCookie());
            }
            sendJson(exchange, 200, "{\"message\":\"Account updated\"}");
        } catch (SQLException e) {
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                sendJson(exchange, 409, "{\"error\":\"Conflict in database information\"}");
            } else {
                System.err.println("Request for account settings failed: " + e.getMessage());
                sendJson(exchange, 500, "{\"error\":\"Unable to update account\"}");
            }
        }
    }

    /**
     * Handles a transaction to delete an account and its associated reviews
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void deleteAccountHandler(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/delete-account")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null) {
            return;
        }
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try (PreparedStatement reviewDelete = conn.prepareStatement(
                    "DELETE FROM review WHERE accountId = ?");
                 PreparedStatement accountDelete = conn.prepareStatement(
                    "DELETE FROM account WHERE accountId = ?")) {
                reviewDelete.setInt(1, request.accountId);
                reviewDelete.executeUpdate();
                accountDelete.setInt(1, request.accountId);
                int deleted = accountDelete.executeUpdate();
                if (deleted == 0) {
                    conn.rollback();
                    sendJson(exchange, 404, "{\"error\":\"Account not found\"}");
                    return;
                }
                conn.commit();
                SESSIONS.entrySet().removeIf(
                        entry -> entry.getValue().accountId == request.accountId);
                exchange.getResponseHeaders().add("Set-Cookie", expiredSessionCookie());
                sendJson(exchange, 200, "{\"message\":\"Account deleted\"}");
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            System.err.println("Account deletion failed: " + e.getMessage());
            sendJson(exchange, 500, "{\"error\":\"Unable to delete account\"}");
        }
    }

    /**
     * Handles requests made by account-settings to fetch an account's reviews
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleMyReviews(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/my-reviews")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null) {
            return;
        }
        try (Connection conn = connect()) {
            StringBuilder json = new StringBuilder("{\"data\":[");
            List<Object[]> reviews = getUserReviews(conn, request.accountId);
            for (int i = 0; i < reviews.size(); i++) {
                if (i > 0) json.append(',');
                Object[] r = reviews.get(i);
                json.append("{\"menuItem\":").append(r[0])
                        .append(",\"itemName\":").append(jsonString(r[1]))
                        .append(",\"menuDate\":").append(jsonString(r[2]))
                        .append(",\"rating\":").append(r[3])
                        .append(",\"averageRating\":").append(r[4])
                        .append('}');
            }
            json.append("]}");
            sendJson(exchange, 200, json.toString());
        } catch (SQLException e) {
            System.err.println("Review history request failed: " + e.getMessage());
            sendJson(exchange, 500, "{\"error\":\"Unable to get reviews\"}");
        }
    }

    /**
     * Handles an api request to delete a review from an account
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleDeleteReview(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/delete-review")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null) {
            return;
        }
        Map<String, String> form = request.form;
        int menuItemId;
        Date menuDate;
        try {
            menuItemId = Integer.parseInt(form.get("menuItem"));
            menuDate = Date.valueOf(form.get("menuDate"));
            if (menuItemId <= 0) {
                sendJson(exchange, 400, "{\"error\":\"Valid review information is required\"}");
                return;
            }
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, "{\"error\":\"Valid review information is required\"}");
            return;
        }
        try (Connection conn = connect()) {
            deleteReview(conn, request.accountId, menuItemId, menuDate);
            sendJson(exchange, 200, "{\"message\":\"Review deleted\"}");
        } catch (SQLException e) {
            System.err.println("Review deletion failed: " + e.getMessage());
            sendJson(exchange, 500, "{\"error\":\"Unable to delete review\"}");
        }
    }

    /**
     * Get all menu items in the system - staff only
     * @param conn Connection to the database
     * @return A list of menu items objects
     * @throws SQLException if the connection is faulty
     */
    private static List<MenuItemRecord> getAllMenuItems(Connection conn) throws SQLException {
        Map<Integer, MenuItemRecord> items = new LinkedHashMap<>();
        String sql =
                "SELECT i.menuItemId, i.itemName, i.itemDescription, i.calories, " +
                        "a.allergenId, a.allergenType " +
                        "FROM menuitem i " +
                        "LEFT JOIN menuitemallergen mia ON i.menuItemId = mia.menuItemId " +
                        "LEFT JOIN allergen a ON a.allergenId = mia.allergenId " +
                        "ORDER BY i.itemName, a.allergenType";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int itemId = rs.getInt("menuItemId");
                    MenuItemRecord item = items.get(itemId);
                    if (item == null) {
                        item = new MenuItemRecord(
                                itemId,
                                rs.getString("itemName"),
                                rs.getString("itemDescription"),
                                rs.getInt("calories"));
                        items.put(itemId, item);
                    }
                    int allergenId = rs.getInt("allergenId");
                    if (!rs.wasNull()) {
                        item.allergens.add(new AllergenRecord(
                                allergenId, rs.getString("allergenType")));
                    }
                }
            }
        }
        return new ArrayList<>(items.values());
    }

    private static List<AllergenRecord> getAllergenRecords(Connection conn) throws SQLException {
        List<AllergenRecord> allergens = new ArrayList<>();
        String sql = "SELECT allergenId, allergenType FROM allergen ORDER BY allergenType";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                allergens.add(new AllergenRecord(rs.getInt("allergenId"), rs.getString("allergenType")));
            }
        }
        return allergens;
    }

    /**
     * Handles an api request to get all menu items
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleGetAllMenuItems(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/staff/all-menu-items")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null || !requireStaff(exchange, request.accountId)) {
            return;
        }
        try (Connection conn = connect()) {
            StringBuilder json = new StringBuilder("{\"data\":[");
            List<MenuItemRecord> menuItems = getAllMenuItems(conn);
            for (int i = 0; i < menuItems.size(); i++) {
                if (i > 0) json.append(',');
                MenuItemRecord item = menuItems.get(i);
                json.append("{\"menuItem\":").append(item.id)
                        .append(",\"itemName\":").append(jsonString(item.name))
                        .append(",\"itemDescription\":").append(jsonString(item.description))
                        .append(",\"calories\":").append(item.calories)
                        .append(",\"allergens\":[");
                for (int j = 0; j < item.allergens.size(); j++) {
                    if (j > 0) json.append(',');
                    AllergenRecord allergen = item.allergens.get(j);
                    json.append("{\"id\":").append(allergen.id)
                            .append(",\"name\":").append(jsonString(allergen.name))
                            .append('}');
                }
                json.append("]}");
            }
            json.append("],\"allergens\":[");
            List<AllergenRecord> allergens = getAllergenRecords(conn);
            for (int i = 0; i < allergens.size(); i++) {
                if (i > 0) json.append(',');
                AllergenRecord allergen = allergens.get(i);
                json.append("{\"id\":").append(allergen.id)
                        .append(",\"name\":").append(jsonString(allergen.name))
                        .append('}');
            }
            json.append("]}");
            sendJson(exchange, 200, json.toString());
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, "{\"error\":\"Argument not accepted\"}");
        } catch (SQLException e) {
            System.err.println("Failed to retrieve all menu items: " + e.getMessage());
            sendJson(exchange, 500, "{\"error\":\"Unable to retrieve all menu items\"}");
        }
    }

    /**
     * On staff screen, show every menu posted to the site, sorted by most recent date
     * @param conn Connection to the database
     * @return A list of all menu dates and associated menu item names
     * @throws SQLException if the connection or query is faulty
     */
    private static List<Object[]> getMenusFromAllDates(Connection conn) throws SQLException {
        List<Object[]> rows = new ArrayList<>();
        String sql =
                "SELECT cml.menuDate, i.menuItemId, i.itemName " +
                        "FROM cafeteriaMenuListing cml " +
                        "JOIN menuItem i ON cml.menuItemId = i.menuItemId " +
                        "ORDER BY menuDate DESC;";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new Object[] {
                            rs.getDate("menuDate").toString(),
                            rs.getInt("menuItemId"),
                            rs.getString("itemName")
                    });
                }
            }
        }
        return rows;
    }

    /**
     * Handles an api request to get all menus on all dates in the database
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleGetMenusFromAllDates(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/staff/all-menus")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null || !requireStaff(exchange, request.accountId)) {
            return;
        }
        try (Connection conn = connect()) {
            StringBuilder json = new StringBuilder("{\"data\":[");
            List<Object[]> menuItems = getMenusFromAllDates(conn);
            for (int i = 0; i < menuItems.size(); i++) {
                if (i > 0) json.append(',');
                Object[] m = menuItems.get(i);
                json.append("{\"menuDate\":").append(jsonString(m[0]))
                        .append(",\"menuItemId\":").append(jsonString(m[1]))
                        .append(",\"itemName\":").append(jsonString(m[2]))
                        .append('}');
            }
            json.append("]}");
            sendJson(exchange, 200, json.toString());
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, "{\"error\":\"Argument not accepted\"}");
        } catch (SQLException e) {
            System.err.println("Failed to retrieve all menu items: " + e.getMessage());
            sendJson(exchange, 500, "{\"error\":\"Unable to retrieve all menus\"}");
        }
    }

    /**
     * Handles a staff API request to add a menu item into the database
     * If provided with an existing ID, edit the item instead
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleAddMenuItem(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/staff/add-menu-item")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null || !requireStaff(exchange, request.accountId)) {
            return;
        }
        Map<String, String> form = request.form;
        String itemName = form.get("itemName");
        String itemDescription = form.get("itemDescription");
        String menuItemIdValue = form.get("menuItemId");
        String caloriesValue = form.get("calories");
        String allergenIdsValue = form.get("allergens");
        int calories;
        int menuItemId = 0;
        Set<Integer> allergenIds = new LinkedHashSet<>();
        if (isBlank(itemName) || itemName.length() > 60
                || (itemDescription != null && itemDescription.length() > 200)) {
            sendJson(exchange, 400, "{\"error\":\"Valid menu item details are required\"}");
            return;
        }
        try {
            calories = Integer.parseInt(caloriesValue);
            if (!isBlank(menuItemIdValue)) {
                menuItemId = Integer.parseInt(menuItemIdValue);
            }
            if (!isBlank(allergenIdsValue)) {
                for (String allergenIdValue : allergenIdsValue.split(",")) {
                    int allergenId = Integer.parseInt(allergenIdValue);
                    if (allergenId <= 0) {
                        throw new NumberFormatException();
                    }
                    allergenIds.add(allergenId);
                }
            }
            if (calories < 0 || (!isBlank(menuItemIdValue) && menuItemId <= 0)) {
                sendJson(exchange, 400, "{\"error\":\"Valid menu item details are required\"}");
                return;
            }
        } catch (NumberFormatException e) {
            sendJson(exchange, 400, "{\"error\":\"Valid menu item details are required\"}");
            return;
        }
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try {
                if (!isBlank(menuItemIdValue)) {
                    String sql = "UPDATE menuItem SET itemName = ?, itemDescription = ?, calories = ? " +
                            "WHERE menuItemId = ?";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setString(1, itemName);
                        ps.setString(2, itemDescription);
                        ps.setInt(3, calories);
                        ps.setInt(4, menuItemId);
                        if (ps.executeUpdate() == 0) {
                            conn.rollback();
                            sendJson(exchange, 404, "{\"error\":\"Menu item not found\"}");
                            return;
                        }
                    }
                } else {
                    String sql = "INSERT INTO menuItem (itemName, itemDescription, calories) VALUES (?, ?, ?)";
                    try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                        ps.setString(1, itemName);
                        ps.setString(2, itemDescription);
                        ps.setInt(3, calories);
                        ps.executeUpdate();
                        try (ResultSet generatedKeys = ps.getGeneratedKeys()) {
                            if (!generatedKeys.next()) {
                                throw new SQLException("Menu item insert did not return an ID");
                            }
                            menuItemId = generatedKeys.getInt(1);
                        }
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM menuItemAllergen WHERE menuItemId = ?")) {
                    ps.setInt(1, menuItemId);
                    ps.executeUpdate();
                }
                if (!allergenIds.isEmpty()) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO menuItemAllergen (menuItemId, allergenId) VALUES (?, ?)")) {
                        for (int allergenId : allergenIds) {
                            ps.setInt(1, menuItemId);
                            ps.setInt(2, allergenId);
                            ps.addBatch();
                        }
                        ps.executeBatch();
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
            sendJson(exchange, 200, "{\"message\":\"Added/edited menu item\"}");
        } catch (SQLException e) {
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                sendJson(exchange, 409, "{\"error\":\"Conflict in database information\"}");
            } else {
                System.err.println("Menu request failed: " + e.getMessage());
                sendJson(exchange, 500, "{\"error\":\"Unable to add menu item\"}");
            }
        }
    }

    /**
     * Handles a staff API request to add a menu item to a menu date
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleAddMenuListing(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/staff/add-menu")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null || !requireStaff(exchange, request.accountId)) {
            return;
        }
        Map<String, String> form = request.form;
        int menuItemId;
        Date menuDate;
        String mealPeriodName = form.get("mealPeriodName");
        try {
            menuItemId = Integer.parseInt(form.get("menuItemId"));
            menuDate = Date.valueOf(form.get("menuDate"));
            if (menuItemId <= 0 || !("Breakfast".equals(mealPeriodName)
                    || "Lunch".equals(mealPeriodName) || "Dinner".equals(mealPeriodName))) {
                sendJson(exchange, 400, "{\"error\":\"Valid menu listing details are required\"}");
                return;
            }
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, "{\"error\":\"Valid menu listing details are required\"}");
            return;
        }
        try (Connection conn = connect()) {
            String sql = "INSERT INTO cafeteriaMenuListing (menuItemId, menuDate, mealPeriodName)" +
                    " VALUES (?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, menuItemId);
                ps.setDate(2, menuDate);
                ps.setString(3, mealPeriodName);
                ps.execute();
            }

            sendJson(exchange, 200, "{\"message\":\"Added menu listing\"}");
        } catch (SQLException e) {
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                sendJson(exchange, 409, "{\"error\":\"Conflict in database information\"}");
            } else {
                System.err.println("Menu request failed: " + e.getMessage());
                sendJson(exchange, 500, "{\"error\":\"Unable to add menu item\"}");
            }
        }
    }

    /**
     * Handles a staff API request to delete a menu item
     * Requires deleting the item, associated menu listing, and reviews
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleDeleteMenuItem(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/staff/delete-menu-item")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null || !requireStaff(exchange, request.accountId)) {
            return;
        }
        Map<String, String> form = request.form;
        int menuItemId;
        try {
            menuItemId = Integer.parseInt(form.get("menuItem"));
            if (menuItemId <= 0) {
                sendJson(exchange, 400, "{\"error\":\"Valid menu item required\"}");
                return;
            }
        } catch (NumberFormatException e) {
            sendJson(exchange, 400, "{\"error\":\"Valid menu item required\"}");
            return;
        }
        try (Connection conn = connect()) {
            // Transaction to delete from cafeteriaMenuListing AND any reviews of that item
            String removeReviews = "DELETE FROM review WHERE menuItem = ?";
            String removeMenuListings = "DELETE FROM cafeteriaMenuListing WHERE menuItemId = ?";
            String removeAllergens = "DELETE FROM menuItemAllergen WHERE menuItemId = ?";
            String removeMenuItem = "DELETE FROM menuItem WHERE menuItemId = ?";
            try (PreparedStatement reviewPs = conn.prepareStatement(removeReviews)) {
                conn.setAutoCommit(false);

                reviewPs.setInt(1, menuItemId);
                reviewPs.executeUpdate(); //delete every associated review due to foreign keys

                PreparedStatement listingPs = conn.prepareStatement(removeMenuListings);
                listingPs.setInt(1, menuItemId);
                listingPs.executeUpdate(); //delete associated menu listings due to foreign keys

                try (PreparedStatement allergenPs = conn.prepareStatement(removeAllergens)) {
                    allergenPs.setInt(1, menuItemId);
                    allergenPs.executeUpdate();
                }

                PreparedStatement itemPs = conn.prepareStatement(removeMenuItem);
                itemPs.setInt(1, menuItemId);
                itemPs.executeUpdate(); //delete item from database

                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }

            sendJson(exchange, 200,
                    "{\"message\":\"Deleted menu item, menu listings, and associated reviews\"}");
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, "{\"error\":\"Valid menu item required\"}");
        } catch (SQLException e) {
            System.err.println("Review deletion failed: " + e.getMessage());
            sendJson(exchange, 500, "{\"error\":\"Unable to delete menu item\"}");
        }
    }

    /**
     * Handles a staff API request to remove a reference to a menu item on a specified date
     * @param exchange the HTTP request and response exchange
     * @throws IOException if the request or response cannot be read or written
     */
    public static void handleDeleteMenuListing(HttpExchange exchange) throws IOException {
        if (!requirePost(exchange, "/api/staff/delete-menu-on-date")) {
            return;
        }
        AuthenticatedAccountRequest request = requireAuthenticatedAccountRequest(exchange);
        if (request == null || !requireStaff(exchange, request.accountId)) {
            return;
        }
        Map<String, String> form = request.form;
        Date menuDate;
        int menuItemId;
        try {
            menuDate = Date.valueOf(form.get("menuDate"));
            menuItemId = Integer.parseInt(form.get("menuItem"));
            if (menuItemId <= 0) {
                sendJson(exchange, 400, "{\"error\":\"Valid menu listing required\"}");
                return;
            }
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, "{\"error\":\"Valid menu listing required\"}");
            return;
        }
        try (Connection conn = connect()) {
            // Transaction to delete from cafeteriaMenuListing AND any reviews of that item
            String removeReviews = "DELETE FROM review WHERE menuItem = ? AND menuDate = ?";
            String removeMenuListing = "DELETE FROM cafeteriaMenuListing WHERE menuItemId = ? AND menuDate = ?";
            try (PreparedStatement reviewPs = conn.prepareStatement(removeReviews)) {
                conn.setAutoCommit(false);

                reviewPs.setInt(1, menuItemId);
                reviewPs.setDate(2, menuDate);
                reviewPs.executeUpdate(); //delete every associated review due to foreign keys

                PreparedStatement listingPs = conn.prepareStatement(removeMenuListing);
                listingPs.setInt(1, menuItemId);
                listingPs.setDate(2, menuDate);
                listingPs.executeUpdate();

                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }

            sendJson(exchange, 200, "{\"message\":\"Deleted menu listing and associated reviews\"}");
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, "{\"error\":\"Valid menu listing required\"}");
        } catch (SQLException e) {
            System.err.println("Review deletion failed: " + e.getMessage());
            sendJson(exchange, 500, "{\"error\":\"Unable to delete menu listing\"}");
        }
    }

    /**
     * Create a secure session for a logged in account
     * @param accountId id of the account logged in
     * @return session for the user
     */
    private static SessionCredentials createSession(int accountId) {
        SESSIONS.entrySet().removeIf(entry -> entry.getValue().expiresAt <= System.currentTimeMillis());
        String sessionToken = randomToken();
        String csrfToken = randomToken();
        SESSIONS.put(sessionToken, new Session(
                accountId, csrfToken, System.currentTimeMillis() + SESSION_LIFETIME_MILLIS));
        return new SessionCredentials(sessionToken, csrfToken);
    }

    /**
     * Generate a random token for a secure session
     * @return string of random characters
     */
    private static String randomToken() {
        byte[] token = new byte[32];
        SECURE_RANDOM.nextBytes(token);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
    }

    /**
     * Create a cookie for a secure session
     * @param sessionToken token of the session to make a cookie for (get randomToken())
     * @return cookie to use in the session
     */
    private static String sessionCookie(String sessionToken) {
        String secure = Boolean.parseBoolean(envOr("COOKIE_SECURE", "false")) ? "; Secure" : "";
        return SESSION_COOKIE + "=" + sessionToken
                + "; Path=/; Max-Age=1800; HttpOnly; SameSite=Strict" + secure;
    }

    /**
     * Decommission a cookie for a session
     * @return string that replaces the cookie
     */
    private static String expiredSessionCookie() {
        String secure = Boolean.parseBoolean(envOr("COOKIE_SECURE", "false")) ? "; Secure" : "";
        return SESSION_COOKIE + "=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict" + secure;
    }

    /**
     * Get the cookie and token associated with a session for use in exchanges
     * @param exchange exchange to monitor and use to get cookies
     * @return the trimmed cookie if completed, null if not completed
     */
    private static String getSessionToken(HttpExchange exchange) {
        String cookieHeader = exchange.getRequestHeaders().getFirst("Cookie");
        if (cookieHeader == null) {
            return null;
        }
        for (String cookie : cookieHeader.split(";")) {
            String trimmed = cookie.trim();
            String prefix = SESSION_COOKIE + "=";
            if (trimmed.startsWith(prefix)) {
                return trimmed.substring(prefix.length());
            }
        }
        return null;
    }

    /**
     * In most exchanges, require that the user is signed in before exchanges permitted
     * @param exchange exchange to monitor to see if it has appropriate cookies
     * @return a valid session if authentication is met,
     * null if the session fails to get permissions
     * @throws IOException if sendJson fails
     */
    private static Session requireAuthenticated(HttpExchange exchange) throws IOException {
        String token = getSessionToken(exchange);
        Session session = token == null ? null : SESSIONS.get(token);
        if (session == null || session.expiresAt <= System.currentTimeMillis()) {
            if (token != null) {
                SESSIONS.remove(token);
            }
            sendJson(exchange, 401, "{\"error\":\"Authentication required\"}");
            return null;
        }

        String suppliedCsrfToken = exchange.getRequestHeaders().getFirst("X-CSRF-Token");
        if (suppliedCsrfToken == null || !MessageDigest.isEqual(
                session.csrfToken.getBytes(StandardCharsets.UTF_8),
                suppliedCsrfToken.getBytes(StandardCharsets.UTF_8))) {
            sendJson(exchange, 403, "{\"error\":\"Invalid CSRF token\"}");
            return null;
        }
        return session;
    }

    private static AuthenticatedAccountRequest requireAuthenticatedAccountRequest(
            HttpExchange exchange) throws IOException {
        Session session = requireAuthenticated(exchange);
        if (session == null) {
            return null;
        }

        Map<String, String> form = readForm(exchange);
        int requestedAccountId;
        try {
            requestedAccountId = Integer.parseInt(form.get("id"));
            if (requestedAccountId <= 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            sendJson(exchange, 400, "{\"error\":\"Valid account id is required\"}");
            return null;
        }
        if (requestedAccountId != session.accountId) {
            sendJson(exchange, 403, "{\"error\":\"Account id does not match session\"}");
            return null;
        }
        return new AuthenticatedAccountRequest(requestedAccountId, form);
    }

    /**
     * Verify the already-authenticated account is a staff member
     * @param exchange exchange to monitor
     * @param accountId authenticated account id
     * @return true if the account is staff, false otherwise
     * @throws IOException if sendJson fails
     */
    private static boolean requireStaff(HttpExchange exchange, int accountId) throws IOException {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT isStaff FROM Account WHERE accountId = ?")) {
            ps.setInt(1, accountId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    SESSIONS.entrySet().removeIf(
                            entry -> entry.getValue().accountId == accountId);
                    sendJson(exchange, 401, "{\"error\":\"Authentication required\"}");
                    return false;
                }
                if (!rs.getBoolean("isStaff")) {
                    sendJson(exchange, 403, "{\"error\":\"Staff authorization required\"}");
                    return false;
                }
            }
            return true;
        } catch (SQLException e) {
            System.err.println("Staff authorization failed: " + e.getMessage());
            sendJson(exchange, 500, "{\"error\":\"Unable to authorize request\"}");
            return false;
        }
    }

    /**
     * Hash a string with the secret key factory
     * @param password password to hash
     * @return A string that looks more complex, but is functionally the same as the input.
     * This is to deter bad behavior from humans accessing the network.
     */
    public static String hashPassword(String password) {
        byte[] salt = new byte[PASSWORD_SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        PBEKeySpec spec = new PBEKeySpec(
                password.toCharArray(), salt, PASSWORD_HASH_ITERATIONS, PASSWORD_HASH_BITS);
        try {
            byte[] hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            Base64.Encoder encoder = Base64.getEncoder();
            return PASSWORD_HASH_PREFIX + "$" + PASSWORD_HASH_ITERATIONS + "$"
                    + encoder.encodeToString(salt) + "$" + encoder.encodeToString(hash);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing is unavailable", e);
        } finally {
            spec.clearPassword();
        }
    }

    /**
     * Verify that a password and a stored hash string are identical after an equation
     * @param password password to check
     * @param storedHash hash string to check
     * @return true if the password is verified
     */
    public static boolean verifyPassword(String password, String storedHash) {
        if (storedHash == null || !storedHash.startsWith(PASSWORD_HASH_PREFIX + "$")) {
            return false;
        }
        String[] parts = storedHash.split("\\$", -1);
        if (parts.length != 4) {
            return false;
        }
        try {
            int iterations = Integer.parseInt(parts[1]);
            if (iterations < 1 || iterations > 2_000_000) {
                return false;
            }
            Base64.Decoder decoder = Base64.getDecoder();
            byte[] salt = decoder.decode(parts[2]);
            byte[] expectedHash = decoder.decode(parts[3]);
            if (salt.length != PASSWORD_SALT_BYTES || expectedHash.length != PASSWORD_HASH_BITS / 8) {
                return false;
            }
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, expectedHash.length * 8);
            try {
                byte[] actualHash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                        .generateSecret(spec).getEncoded();
                return MessageDigest.isEqual(expectedHash, actualHash);
            } finally {
                spec.clearPassword();
            }
        } catch (IllegalArgumentException e) {
            return false;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password verification is unavailable", e);
        }
    }

    /**
     * Check if an email is valid (match with consistency)
     * @param email email to check
     * @return true if the email exists, less than 60 characters, and matches a format
     */
    private static boolean isValidEmail(String email) {
        return email != null && email.length() <= 60
                && email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    }

    /**
     * Filter each handle method to only accept requests to their endpoint
     * @param exchange HTTP exchange of information
     * @param expectedPath expected path to the API
     * @return true if the method being requested is allowed
     * @throws IOException if the request cannot be fulfilled
     */
    private static boolean requirePost(HttpExchange exchange, String expectedPath) throws IOException {
        if (!expectedPath.equals(exchange.getRequestURI().getPath())) {
            sendJson(exchange, 404, "{\"error\":\"Not found\"}");
            return false;
        }
        if (!"POST".equals(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Allow", "POST");
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return false;
        }
        return true;
    }

    /**
     * Read and decode a String sent by an HTTPExchange form
     * @param exchange HttpExchange to read from
     * @return Each string key from the form and its corresponding data
     * @throws IOException if the stream cannot be completely read
     */
    private static Map<String, String> readForm(HttpExchange exchange) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int count;
        try (InputStream input = exchange.getRequestBody()) {
            while ((count = input.read(buffer)) != -1) {
                body.write(buffer, 0, count);
            }
        }

        Map<String, String> form = new HashMap<>();
        String encodedForm = new String(body.toByteArray(), StandardCharsets.UTF_8);
        for (String pair : encodedForm.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            String[] parts = pair.split("=", 2);
            String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8.name());
            String value = parts.length == 2
                    ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8.name())
                    : "";
            form.put(key, value);
        }
        return form;
    }

    /**
     * Gets main page requests
     * @param exchange HTTP request
     * @throws IOException if the path to the request is not found
     */
    private static void handleFrontend(HttpExchange exchange) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }

        Path root = Paths.get(FRONTEND_DIR).toAbsolutePath().normalize();
        String requestedPath = exchange.getRequestURI().getPath();
        String relativePath = "/".equals(requestedPath) ? "menu.html" : requestedPath.substring(1);
        Path file = root.resolve(relativePath).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            sendJson(exchange, 404, "{\"error\":\"Not found\"}");
            return;
        }

        String contentType = Files.probeContentType(file);
        if (contentType == null) {
            contentType = "application/octet-stream";
        }
        exchange.getResponseHeaders().set("Content-Type", contentType);
        byte[] content = Files.readAllBytes(file);
        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(content);
        }
    }

    /**
     * Send JSON across the HTTP network
     * @param exchange the HTTP request and response exchange
     * @param status number status of the request (such as 200, 400, etc.)
     * @param body information sent by the HTTP request
     * @throws IOException if the request or response cannot be read or written
     */
    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] content = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, content.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(content);
        }
    }

    /**
     * Helper method to check if a String value is blank
     * @param value String to check
     * @return true if value is null or empty
     */
    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}