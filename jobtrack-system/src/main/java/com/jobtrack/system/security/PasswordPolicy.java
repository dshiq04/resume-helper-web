package com.jobtrack.system.security;

import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;

import java.util.Locale;
import java.util.Set;

/**
 * 密码强度策略。
 *
 * <p>长度 8-64 位，至少包含字母、数字、特殊字符中的两类，
 * 且不能使用常见弱密码（如 12345678、password 等）。</p>
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 64;
    public static final String MESSAGE =
            "密码长度需为 8-64 位，且至少包含字母、数字、特殊字符中的两类，不能使用常见弱密码";

    private static final Set<String> WEAK_PASSWORDS = Set.of(
            "12345678", "123456789", "1234567890", "87654321",
            "password", "password1", "password123", "passw0rd",
            "qwerty123", "qwertyuiop", "abc12345", "abcd1234",
            "11111111", "00000000", "admin123", "admin1234",
            "iloveyou", "welcome1", "letmein1", "resumetrail");

    private PasswordPolicy() {
    }

    public static boolean isValid(String password) {
        if (password == null) {
            return false;
        }
        int length = password.length();
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            return false;
        }
        if (password.chars().anyMatch(Character::isWhitespace)) {
            return false;
        }
        if (WEAK_PASSWORDS.contains(password.toLowerCase(Locale.ROOT))) {
            return false;
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        boolean hasSymbol = false;
        for (char ch : password.toCharArray()) {
            if (Character.isLetter(ch)) {
                hasLetter = true;
            } else if (Character.isDigit(ch)) {
                hasDigit = true;
            } else {
                hasSymbol = true;
            }
        }
        int categories = (hasLetter ? 1 : 0) + (hasDigit ? 1 : 0) + (hasSymbol ? 1 : 0);
        return categories >= 2;
    }

    /** 校验失败抛出 400 参数错误，使用统一的错误码与提示文案。 */
    public static void validate(String password) {
        if (!isValid(password)) {
            throw BusinessException.badRequest(ErrorCodes.WEAK_PASSWORD, MESSAGE);
        }
    }
}
