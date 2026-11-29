package com.healthcare.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AuthServiceRulesTest {

    @Test
    void passwordRules() {
        assertNotNull(AuthService.checkPasswordRules(null));
        assertNotNull(AuthService.checkPasswordRules("short1"));
        assertNotNull(AuthService.checkPasswordRules("onlyletters"));
        assertNotNull(AuthService.checkPasswordRules("12345678"));
        assertNull(AuthService.checkPasswordRules("letters123"));
    }

    @Test
    void generatedTemporaryPasswordsFollowTheRules() {
        for (int i = 0; i < 50; i++) {
            assertNull(AuthService.checkPasswordRules(AdminService.randomPassword(12)));
        }
    }
}
