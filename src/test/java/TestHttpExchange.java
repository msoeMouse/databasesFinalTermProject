/**
 * This class is used throughout tests to mock HTTP exchanges
 * Author: Jack Brickl
 */

import backend.ReviewApp;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Helper method that creates a mock HTTPExchange.
 */
public class TestHttpExchange extends HttpExchange {
    private final Headers requestHeaders = new Headers();
    private final Headers responseHeaders = new Headers();
    private final Map<String, Object> attributes = new HashMap<>();
    private InputStream requestBody;
    private final ByteArrayOutputStream responseBody = new ByteArrayOutputStream();
    private int responseCode = -1;
    private String uri;

    public static String generateTestEmail() {
        return "test" + UUID.randomUUID().toString().replace("-", "") + "@test.com";
    }

    /**
     * Removes a test account from the database, including any reviews associated with it
     * @param testEmail email of the account to remove
     * @throws SQLException if the database cannot be accessed
     */
    public static void removeTestAccount(String testEmail) throws SQLException {
        try (Connection conn = ReviewApp.connect()) {
             String sql_get = "SELECT accountId FROM account WHERE email = ?";
             PreparedStatement psGet = conn.prepareStatement(sql_get);
             psGet.setString(1, testEmail);

             ResultSet rs = psGet.executeQuery();
             if (rs.next()) {
                 int accountId = rs.getInt(1);
                 try (PreparedStatement psReviews =
                              conn.prepareStatement("DELETE FROM review WHERE accountId = ?")) {
                     psReviews.setInt(1, accountId);
                     psReviews.executeUpdate();
                 }
                 try (PreparedStatement psDelete =
                              conn.prepareStatement("DELETE FROM account WHERE accountId = ?")) {
                     psDelete.setInt(1, accountId);
                     psDelete.executeUpdate();
                 }
             }
        }
    }

    /**
     * Creates a set of credentials for a test account
     * @return the credentials for the test account
     * @throws IOException if the account cannot be created or logged in
     * @throws SQLException if the database cannot be accessed
     */
    public static AccountCredentials createAccountCredentials() throws IOException, SQLException {
        String email = generateTestEmail();
        TestHttpExchange signup = new TestHttpExchange(
                "email=" + email + "&password=test123", "/api/signup");
        ReviewApp.handleSignup(signup);
        if (signup.getResponseCode() != 201) {
            throw new IOException("Unable to create test account: " + signup.responseBody());
        }

        TestHttpExchange login = new TestHttpExchange(
                "email=" + email + "&password=test123", "/api/login");
        ReviewApp.handleLogin(login);
        if (login.getResponseCode() != 200) {
            throw new IOException("Unable to log in test account: " + login.responseBody());
        }

        Matcher accountIdMatcher =
                Pattern.compile("\"accountId\":(\\d+)").matcher(login.responseBody());
        Matcher csrfMatcher =
                Pattern.compile("\"csrfToken\":\"([^\"]+)\"").matcher(login.responseBody());
        if (!accountIdMatcher.find() || !csrfMatcher.find()) {
            throw new IOException("Login did not return session credentials");
        }

        String cookie = login.getResponseHeaders().getFirst("Set-Cookie").split(";", 2)[0];
        return new AccountCredentials(
                email,
                Integer.parseInt(accountIdMatcher.group(1)),
                cookie,
                csrfMatcher.group(1));
    }

    /**
     * Represents the credentials for a test account
     */
    public static final class AccountCredentials {
        public final String email;
        public final int accountId;
        public final String cookie;
        public final String csrfToken;

        private AccountCredentials(String email, int accountId, String cookie, String csrfToken) {
            this.email = email;
            this.accountId = accountId;
            this.cookie = cookie;
            this.csrfToken = csrfToken;
        }
    }

    /**
     * Mocks an exchange with the backend server
     * @param requestBody Request to mock send to the server
     * @param uri endpoint to send the mock request to
     *            Example: "/api/login"
     */
    protected TestHttpExchange(String requestBody, String uri) {
        this.requestBody =
                new ByteArrayInputStream(requestBody.getBytes(StandardCharsets.UTF_8));
        this.uri = uri;
    }

    @Override
    public Headers getRequestHeaders() {
        return requestHeaders;
    }

    @Override
    public Headers getResponseHeaders() {
        return responseHeaders;
    }

    @Override
    public URI getRequestURI() {
        return URI.create(uri);
    }

    @Override
    public String getRequestMethod() {
        return "POST";
    }

    @Override
    public HttpContext getHttpContext() {
        return null;
    }

    @Override
    public void close() {

    }

    @Override
    public InputStream getRequestBody() {
        return requestBody;
    }

    @Override
    public OutputStream getResponseBody() {
        return responseBody;
    }

    @Override
    public void sendResponseHeaders(int responseCode, long responseLength) {
        this.responseCode = responseCode;
    }

    @Override
    public InetSocketAddress getRemoteAddress() {
        return null;
    }

    @Override
    public int getResponseCode() {
        return responseCode;
    }

    @Override
    public InetSocketAddress getLocalAddress() {
        return null;
    }

    @Override
    public String getProtocol() {
        return "HTTP/1.1";
    }

    @Override
    public Object getAttribute(String name) {
        return attributes.get(name);
    }

    @Override
    public void setAttribute(String name, Object value) {
        attributes.put(name, value);
    }

    @Override
    public void setStreams(InputStream input, OutputStream output) {
        if (input != null) {
            requestBody = input;
        }
    }

    @Override
    public HttpPrincipal getPrincipal() {
        return null;
    }

    /**
     * Returns the response body as a string
     * @return the response body as a string
     */
    public String responseBody() {
        return responseBody.toString();
    }
}