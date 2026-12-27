package com.risk.dshr.security;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.SysUserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * JWT 请求认证过滤器。
 *
 * 每次请求重新读取数据库中的用户状态、角色和会话版本。
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    private final SysUserRepository sysUserRepository;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            SysUserRepository sysUserRepository
    ) {
        this.jwtService = jwtService;
        this.sysUserRepository = sysUserRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authorization = request.getHeader(
                HttpHeaders.AUTHORIZATION
        );

        if (authorization == null
                || !authorization.startsWith("Bearer ")) {

            filterChain.doFilter(request, response);
            return;
        }

        String token = authorization.substring(7).trim();

        try {

            if (token.isEmpty()) {
                filterChain.doFilter(request, response);
                return;
            }

            JwtService.TokenClaims claims =
                    jwtService.parseToken(token);

            Optional<SysUser> optionalUser =
                    sysUserRepository.findById(claims.userId());

            if (optionalUser.isPresent()) {

                SysUser user = optionalUser.get();

                boolean active =
                        user.getStatus() == UserStatus.ACTIVE;

                boolean usernameMatches =
                        user.getUsername().equals(claims.username());

                boolean tokenVersionMatches =
                        user.getTokenVersion()
                                == claims.tokenVersion();

                if (active
                        && usernameMatches
                        && tokenVersionMatches) {

                    CurrentUser currentUser = new CurrentUser(
                            user.getId(),
                            user.getUsername(),
                            user.getRole()
                    );

                    var authentication =
                            new UsernamePasswordAuthenticationToken(
                                    currentUser,
                                    null,
                                    List.of(
                                            new SimpleGrantedAuthority(
                                                    "ROLE_" + user.getRole().name()
                                            )
                                    )
                            );

                    SecurityContextHolder.getContext()
                            .setAuthentication(authentication);
                }
            }

        } catch (JwtException | IllegalArgumentException exception) {

            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }
}
