package com.healthcare.security;

public interface PasswordHasher {
    //creates a salted hash of a password
    String hash(String password);

    //checks a password against a stored hash
    boolean verify(String password, String stored);

    //checks if the stored hash is weaker than the current settings
    boolean needsRehash(String stored);
}
