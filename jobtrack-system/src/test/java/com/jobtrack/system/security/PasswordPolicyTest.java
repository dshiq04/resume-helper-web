package com.jobtrack.system.security;

import com.jobtrack.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {

    @Test
    void acceptsStrongPasswords() {
        assertThat(PasswordPolicy.isValid("Resume@2026")).isTrue();
        assertThat(PasswordPolicy.isValid("abcd1234x")).isTrue();
        assertThat(PasswordPolicy.isValid("a".repeat(64))).isFalse(); // 单一字符类别
    }

    @Test
    void rejectsWeakOrInvalidPasswords() {
        assertThat(PasswordPolicy.isValid(null)).isFalse();
        assertThat(PasswordPolicy.isValid("123456")).isFalse();
        assertThat(PasswordPolicy.isValid("12345678")).isFalse();
        assertThat(PasswordPolicy.isValid("Password")).isFalse(); // 仅字母
        assertThat(PasswordPolicy.isValid("password")).isFalse();
        assertThat(PasswordPolicy.isValid("abc 12345")).isFalse();
        assertThat(PasswordPolicy.isValid("a".repeat(65))).isFalse();
    }

    @Test
    void validateThrowsBusinessException() {
        assertThatThrownBy(() -> PasswordPolicy.validate("12345678"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("8-64");
    }
}
