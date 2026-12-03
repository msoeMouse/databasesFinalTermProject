/**
 * Test the features of the ReviewApp class
 * Author: Jack Brickl
 */

import com.sun.net.httpserver.HttpExchange;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class UnitTests {

    @Test
    void loginHandler200() throws IOException {
            // Arrange
            HttpExchange exchange = mock(HttpExchange.class);

            when(exchange.getRequestMethod()).thenReturn("POST");
            when(exchange.getRequestURI()).thenReturn(URI.create("/api/login"));

            String requestBody = "email=abc, password=test123";

            when(exchange.getRequestBody()).thenReturn(
                    new ByteArrayInputStream(requestBody.getBytes())
            );

            ByteArrayOutputStream responseBody = new ByteArrayOutputStream();

            when(exchange.getResponseBody()).thenReturn(responseBody);

            // Act
            ReviewApp.handleLogin(exchange);

            // Assert
            verify(exchange).sendResponseHeaders(200, anyLong());

            String response = responseBody.toString();

            assertTrue(response.contains("Email and password are required"));
    }

    @Test
    void loginHandlerMissingUsername() throws IOException {
        // Arrange
        HttpExchange exchange = mock(HttpExchange.class);

        when(exchange.getRequestMethod()).thenReturn("POST");
        when(exchange.getRequestURI()).thenReturn(URI.create("/api/login"));

        String requestBody = "email=abc";

        when(exchange.getRequestBody()).thenReturn(
                new ByteArrayInputStream(requestBody.getBytes())
        );

        ByteArrayOutputStream responseBody = new ByteArrayOutputStream();

        when(exchange.getResponseBody()).thenReturn(responseBody);

        // Act
        ReviewApp.handleLogin(exchange);

        // Assert
        verify(exchange).sendResponseHeaders(400, anyLong());

        String response = responseBody.toString();

        assertTrue(response.contains("Email and password are required"));
    }
}