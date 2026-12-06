package src.test.java;

import backend.ReviewApp;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test the signup endpoint
 */
public class SignupTests {
    private String testEmail;

    @AfterEach
    void removeTestAccount() throws SQLException {
        if (testEmail != null) {
            TestHttpExchange.removeTestAccount(testEmail);
        }
    }

    /**
     * Fail signup when missing a password
     * @throws IOException if the handler method fails
     */
    @Test
    void signupHandlerMissingPassword() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("email=abc", "/api/signup");

        ReviewApp.handleSignup(exchange);

        assertEquals(400, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Email and password are required"));
    }

    /**
     * Fail signup when missing an email
     * @throws IOException if the handler method fails
     */
    @Test
    void signupHandlerMissingEmail() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("password=test123", "/api/signup");

        ReviewApp.handleSignup(exchange);

        assertEquals(400, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Email and password are required"));
    }

    /**
     * Fail signup when missing a body
     * @throws IOException if the handler method fails
     */
    @Test
    void signupHandlerMissingBody() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/signup");

        ReviewApp.handleSignup(exchange);

        assertEquals(400, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Email and password are required"));
    }

    /**
     * Succeed at sign up with email and password
     * @throws IOException if the handler method fails
     */
    @Test
    void signupHandlerPass() throws IOException {
        testEmail = TestHttpExchange.generateTestEmail();
        TestHttpExchange exchange = new TestHttpExchange("email=" + testEmail + "&password=b", "/api/signup");

        ReviewApp.handleSignup(exchange);

        assertEquals(201, exchange.getResponseCode());
    }
}
