import org.junit.jupiter.api.Test;
import backend.ReviewApp;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test the password hashing system
 */
class PasswordHashTests {
    /**
     * Can the password be salted and reverted?
     */
    @Test
    void passwordHashIsSaltedAndVerifiable() {
        String firstHash = ReviewApp.hashPassword("correct horse battery staple");
        String secondHash = ReviewApp.hashPassword("correct horse battery staple");

        assertNotEquals(firstHash, secondHash);
        assertTrue(ReviewApp.verifyPassword("correct horse battery staple", firstHash));
        assertFalse(ReviewApp.verifyPassword("wrong password", firstHash));
        assertFalse(ReviewApp.verifyPassword("correct horse battery staple", "plaintext"));
    }

    /**
     * Is the salted format compatible with current SQL database?
     */
    @Test
    void sampleSqlPasswordsUseTheApplicationHashFormat() {
        assertTrue(ReviewApp.verifyPassword(
                "SeventyB",
                "pbkdf2-sha256$600000$BguPxZpGaIm3ZWSUvnJy/w==$z4THkxPJAi1fqgNdBabF8zk/xy14X4h2GQyKYsBrxIE="));
        assertTrue(ReviewApp.verifyPassword(
                "SqueakSqueak",
                "pbkdf2-sha256$600000$UoGTZ5PpbRPKe6BCFRQC+g==$7/vIwKRPoUjBzqclW8H41uKHNChXRrJPyfOIzUtHp3k="));
        assertTrue(ReviewApp.verifyPassword(
                "HalfLife3When",
                "pbkdf2-sha256$600000$kMiHnpJMCvBE4YmL8Nr9zw==$jrJWtsmShgkGLug/A8DHCHwAHOhxU414h/XJP7WOrgo="));
    }

    /**
     * Test if short user passwords can still be hashed
     */
    @Test
    void shortUserPasswordsRemainValidAndAreHashed() {
        String hash = ReviewApp.hashPassword("b");

        assertTrue(ReviewApp.isValidUserPassword("b"));
        assertTrue(ReviewApp.verifyPassword("b", hash));
        assertFalse(ReviewApp.verifyPassword(hash, hash));
        assertFalse(ReviewApp.isValidUserPassword(""));
        assertFalse(ReviewApp.isValidUserPassword("a".repeat(46)));
    }
}
