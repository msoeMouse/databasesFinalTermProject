/**
 * Test the features of the ReviewApp class
 * Author: Jack Brickl
 */

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class UnitTests {

    @Test
    void loginHandlerMissingPassword() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("email=abc", "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(400, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Email and password are required"));
    }

    @Test
    void loginHandlerMissingEmail() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("password=test123", "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(400, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Email and password are required"));
    }

    @Test
    void loginHandlerMissingBody() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("", "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(400, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Email and password are required"));
    }

    @Test
    void loginHandlerWithoutValidation() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("email=abc&password=test123",
                "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(500, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Unable to complete login"));
    }

    @Test
    void loginHandlerWithoutAccount() throws IOException {
        TestHttpExchange exchange = new TestHttpExchange("email=abc&password=test123",
                "/api/login");

        ReviewApp.handleLogin(exchange);

        assertEquals(401, exchange.getResponseCode());
        assertTrue(exchange.responseBody().contains("Invalid email or password"));
    }

    /**
     * Helper method that creates a mock HTTPExchange.
     */
    private static class TestHttpExchange extends HttpExchange {
        private final Headers requestHeaders = new Headers();
        private final Headers responseHeaders = new Headers();
        private final Map<String, Object> attributes = new HashMap<>();
        private InputStream requestBody;
        private final ByteArrayOutputStream responseBody = new ByteArrayOutputStream();
        private int responseCode = -1;
        private String uri;

        /**
         * Mocks an exchange with the backend server
         * @param requestBody Request to mock send to the server
         * @param uri endpoint to send the mock request to
         *            Example: "/api/login"
         */
        private TestHttpExchange(String requestBody, String uri) {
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

        private String responseBody() {
            return responseBody.toString();
        }
    }
}