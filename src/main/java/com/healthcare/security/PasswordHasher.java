package com.healthcare.security;

/** Turns a password into a storable hash and checks a password against a stored hash. */
public interface PasswordHasher {

    /** @return a new salted hash; two calls with the same password return different text */
    String hash(String password);

    /** @return true when the password matches the stored hash (false for malformed hashes) */
    boolean verify(String password, String stored);

    /** @return true when the stored hash uses weaker settings than today's and should be re-saved */
    boolean needsRehash(String stored);
}
