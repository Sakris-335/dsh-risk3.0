package com.risk.dshr.service;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.JwtService;
import com.risk.dshr.service.dto.LoginRequest;
import com.risk.dshr.service.dto.LoginResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private final SysUserRepository sysUserRepository;

    private final PasswordEncoder passwordEncoder;

    private final JwtService jwtService;

    public AuthService(
            SysUserRepository sysUserRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.sysUserRepository = sysUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /**
     * 用户登录。
     *
     * 仅允许 ACTIVE 用户使用有效 BCrypt 密码登录。
     */
    public LoginResponse login(LoginRequest request) {

        if (request == null) {
            throw new BadCredentialsException(
                    "用户名或密码错误"
            );
        }

        SysUser user = sysUserRepository.findByUsername(
                        request.username()
                )
                .orElseThrow(() ->
                        new BadCredentialsException(
                                "用户名或密码错误"
                        )
                );

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new BadCredentialsException(
                    "用户名或密码错误"
            );
        }

        String passwordHash = user.getPasswordHash();

        if (passwordHash == null
                || !passwordHash.startsWith("$2")) {
            throw new BadCredentialsException(
                    "账号密码尚未完成安全初始化，请联系管理员"
            );
        }

        boolean passwordMatches;

        try {
            passwordMatches = passwordEncoder.matches(
                    request.password(),
                    passwordHash
            );
        } catch (IllegalArgumentException exception) {
            passwordMatches = false;
        }

        if (!passwordMatches) {
            throw new BadCredentialsException(
                    "用户名或密码错误"
            );
        }

        String token = jwtService.generateToken(user);

        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds()
        );
    }
}