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
        AllergenHttpExchange exchange = new AllergenHttpExchange("", "/api/allergens");
        ReviewApp.handleAllergens(exchange);
        assertEquals(200, exchange.getResponseCode());
    }

    /**
     * Fail when using the PUSH request header instead of GET
     * @throws IOException if the handler method fails
     */
    @Test
    void useWrongRequest() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/allergens");
        ReviewApp.handleAllergens(exchange);
        assertEquals(405, exchange.getResponseCode());
    }

    /**
     * Private class that uses the GET method instead of the POST method
     */
    private class AllergenHttpExchange extends TestHttpExchange {
        public AllergenHttpExchange(String requestBody, String uri) {
            super(requestBody, uri);
        }

        @Override
        public String getRequestMethod() {
            return "GET";
        }
    }

}
