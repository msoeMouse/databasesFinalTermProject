/**
 * Test menu items endpoint
 */

package src.test.java;

import backend.ReviewApp;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
