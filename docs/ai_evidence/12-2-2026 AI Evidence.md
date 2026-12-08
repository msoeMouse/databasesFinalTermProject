https://chatgpt.com/share/6b105318-7c9c-83ea-bd98-7958b33bc71e

"To test an HTTP server backend, I need to mock interactions using JUnit on HTTPExchange. How do I start writing tests for this? Do not write all tests for this. Start with this method for example:

private static void handleLogin(HttpExchange exchange) throws IOException {
if (!requirePost(exchange, "/api/login")) {
return;
}
Map<String, String> form = readForm(exchange);
String email = form.get("email");
String password = form.get("password");
if (isBlank(email) || isBlank(password)) {
sendJson(exchange, 400, "{\"error\":\"Email and password are required\"}");
return;
}"