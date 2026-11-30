package com.tenanthub.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class BcryptPasswordTest {
    @Test
    void validatesUtf8BytesRatherThanCharacters() {
        var validator = new BcryptPassword.Validator();
        assertThat(validator.isValid("\u00e9".repeat(36), null)).isTrue();
        assertThat(validator.isValid("\u00e9".repeat(37), null)).isFalse();
    }
}
