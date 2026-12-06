/**
 * Tests the allergen endpoint
 * Author: Jack Brickl
 */

package src.test.java;

import backend.ReviewApp;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests for allergens, an api endpoint that does not take input
 */
public class AllergenTests {
    /**
     * Test that the endpoint can return a value
     * @throws IOException if the handler method fails
     */
    @Test
    void allergenEndpoint() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/allergens");
        ReviewApp.handleAllergens(exchange);
        assertEquals(201, exchange.getResponseCode());
    }

}
