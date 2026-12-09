import backend.ReviewApp;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test loading the menu page (the starting page)
 */
public class MenuTests {

    /**
     * Fail when given a misformed date
     * @throws IOException if the handler method fails
     */
    @Test
    void badDate() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("date=abc", "/api/menu");

        ReviewApp.handleMenu(exchange);

        assertEquals(400, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Date must use YYYY-MM-DD format"));
    }

    /**
     * Get the menu listings from the database
     * @throws IOException if the handler method fails
     */
    @Test
    void successfulMenu() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("date=2026-11-17", "/api/menu");

        ReviewApp.handleMenu(exchange);

        assertEquals(201, exchange.getResponseCode());
    }
}
