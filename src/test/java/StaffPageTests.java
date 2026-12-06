/**
 * Tests for pages accessible only to staff
 * Author: Jack Brickl
 */

package src.test.java;

import backend.ReviewApp;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests for the endpoints /api/staff/all-menu-items and /api/staff/all-menus
 */
public class StaffPageTests {

    /**
     * Fetch every menu item in the database
     */
    @Test
    void fetchAllItems() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/staff/all-menu-items");

        ReviewApp.handleGetAllMenuItems(exchange);

        assertEquals(200, exchange.getResponseCode());
    }

    /**
     * Fetch every menu date and item associated with it
     */
    @Test
    void fetchAllMenus() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/staff/all-menus");

        ReviewApp.handleGetMenusFromAllDates(exchange);

        assertEquals(200, exchange.getResponseCode());
    }
}
