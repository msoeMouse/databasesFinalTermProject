# Cafeteria Review Application
This application simulates an application to leave reviews on menu items in a cafeteria.
The database stores these menu items and the reviews. The backend sends user information
to the database. The frontend is an interface to get user information.

## Setting Up The Database and Application
You need a running MySQL server, MySQL Workbench, and a JDK. The frontend and
backend are served from the same Java server, so the browser can call the API
without separate CORS configuration.

1. For a fresh database, run `database/finalProjectSetup.sql`, then
   `database/sample_data.sql`. For an existing database, run
   `database/security_migration.sql` instead; it widens the password column and
   does not delete existing data. Existing plaintext passwords are upgraded to
   salted PBKDF2 hashes when their owners next log in.
2. Create the least-privilege application database user. Replace the password
   placeholder in `database/app_user.sql` and run the script in Workbench.
   The application user needs data access only, not schema-administration
   privileges.
3. From PowerShell at the repository root, set the environment variable `DB_PASSWORD` to
the password defined in `database/app_user.sql`.

   ```powershell
   $env:DB_PASSWORD = "CAFETERIA_PLACEHOLDER"
   ```

   Optionally set `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, and
   `COOKIE_SECURE`. Defaults are `localhost`, `3306`, `cafeteriareviewdb`, and
   `cafeteria_app`; set `COOKIE_SECURE=true` when serving over HTTPS.
4. Compile the backend from the repository root:

   ```powershell
   javac -cp ".;mysql-connector-j-8.4.0.jar" -d out backend\ReviewApp.java
   ```
5. Start the server in the same terminal:

   ```powershell
   java -cp "out;mysql-connector-j-8.4.0.jar" backend.ReviewApp
   ```

6. Open <http://localhost:8080/>. The Java server serves the login page and
   handles `POST /api/login` and `POST /api/signup`. Stop it with Ctrl+C.

`HTTP_PORT` can override port 8080, and `FRONTEND_DIR` can override the
`frontend` directory. The MySQL Connector/J jar in the repository is the JDBC
driver required to connect to MySQL.

If you need to reset the database, running `finalProjectSetup.sql` again drops
and recreates its tables, so it deletes existing data.
If you already created the tables and need to preserve their data, add the
unique email index once in Workbench instead:

```sql
ALTER TABLE Account ADD UNIQUE INDEX accountEmail_UNIQUE (email);
```

Login creates an in-memory server-side session. The browser receives an
HttpOnly, SameSite cookie and sends a CSRF token with protected requests.
Sessions expire after 30 minutes and are cleared when the server restarts.
HTTPS is required outside local development; set `COOKIE_SECURE=true` when
HTTPS is enabled.

Users enter ordinary passwords of 1 to 45 characters in the signup, login, and
account settings forms. The application hashes passwords before storing them;
the long PBKDF2 values in SQL seed files are storage hashes, not passwords to
enter into the forms. Short passwords are easier to guess, so prefer a longer
password when practical.

## Testing the Application
Tests are located in src/test/java directory. To run the tests, follow these steps:
1. Ensure you have `Maven` installed.
2. In a terminal, run
```powershell
mvn test
```

### Testing with IntelliJ
Alternatively, if you have IntelliJ, you can make a configuration with these steps:
1. Create a JUnit configuration
2. Set the environment variable ```DB_PASSWORD``` to the password of the user in 
the database defined in `database/app_user.sql`.