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
    void getAccountById() throws IOException {
        //TODO: use a test Id instead of JAK's ID
        TestHttpExchange exchange = new TestHttpExchange("id=1", "/api/account-information");

        ReviewApp.handleLoadAccountSettings(exchange);

        assertEquals(201, exchange.getResponseCode());
    }
}
