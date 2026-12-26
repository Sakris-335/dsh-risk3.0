package com.risk.dshr.security;

import java.nio.charset.StandardCharsets;

public final class PasswordPolicy {

    private static final int MIN_LENGTH = 12;

    private static final int MAX_LENGTH = 72;

    private PasswordPolicy() {
    }

    public static void validate(String password) {
        if (password == null) {
            throw new IllegalArgumentException("密码不能为空");
        }

        if (password.length() < MIN_LENGTH
                || password.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "密码长度必须在12到72个字符之间"
            );
        }

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(
                    "密码 UTF-8 编码长度不能超过72字节"
            );
        }

        boolean hasUppercase = false;
        boolean hasLowercase = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;

        for (int i = 0; i < password.length(); i++) {
            char character = password.charAt(i);

            if (Character.isUpperCase(character)) {
                hasUppercase = true;
            } else if (Character.isLowerCase(character)) {
                hasLowercase = true;
            } else if (Character.isDigit(character)) {
                hasDigit = true;
            } else {
                hasSpecial = true;
            }
        }

        if (!hasUppercase
                || !hasLowercase
                || !hasDigit
                || !hasSpecial) {
            throw new IllegalArgumentException(
                    "密码必须同时包含大写字母、小写字母、数字和特殊字符"
            );
        }
    }
}