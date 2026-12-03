/**
 * Test the features of the ReviewApp class
 * Author: Jack Brickl
 */

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * UnitTests tests the endpoints of the backend under many conditions
 */
public class LoginTests {
    private String testEmail;

    @AfterEach
    void removeTestAccount() {
        if (testEmail == null) {
            return;
        }

        try (Connection conn = ReviewApp.connect()) {
            String sql_get = "SELECT accountId FROM account WHERE email = ?";
            PreparedStatement psGet = conn.prepareStatement(sql_get);
            psGet.setString(1, testEmail);

            ResultSet rs = psGet.executeQuery();

            String sqlRemove = "DELETE FROM account WHERE accountId = ?";
            PreparedStatement psDelete = conn.prepareStatement(sqlRemove);
            psDelete.setString(1, rs.getString(1));
            psDelete.executeUpdate();

        } catch (SQLException e) {
            System.out.println(e.getMessage());
        }
    }

    /**
     * Fail login when missing a password
     * @throws IOException if the handler method fails
     */
    @Test
    void loginHandlerMissingPassword() throws IOException {
        testEmail = "test" + System.currentTimeMillis() + "@test.com";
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
    @Test
    void loginHandlerWithoutValidation() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("email=abc&password=test123",
                "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(500, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Unable to complete login"));
    }

    /**
     * Fail login when the account does not exist in the database
     * @throws IOException if the handler method fails
     */
    @Test
    void loginHandlerWithoutAccount() throws IOException {
        testEmail = "test" + System.currentTimeMillis() + "@test.com";
        TestHttpExchange exchange = new TestHttpExchange("email=" + testEmail + "&password=test123",
                "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(401, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Invalid email or password"));
    }

    
}