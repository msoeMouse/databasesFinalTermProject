package src.test.java;

import backend.ReviewApp;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Get account information from the endpoint
 */
public class AccountInformationTests {

    @Test
    void accountInformationRequiresASession() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("id=1", "/api/account-information");

        ReviewApp.handleLoadAccountSettings(exchange);

        assertEquals(401, exchange.getResponseCode());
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
}
