package com.risk.dshr.config;

import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.JwtAuthenticationFilter;
import com.risk.dshr.security.JwtService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(
            JwtService jwtService,
            SysUserRepository sysUserRepository
    ) {
        return new JwtAuthenticationFilter(
                jwtService,
                sysUserRepository
        );
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) throws Exception {

        http
                .csrf(csrf -> csrf.disable())

                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .formLogin(form -> form.disable())

                .httpBasic(basic -> basic.disable())

                .authorizeHttpRequests(authorize -> authorize

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/auth/login"
                        ).permitAll()

                        /*
                         * 组合兼容性检查允许访客执行。
                         *
                         * 是否允许匿名请求、是否限流、
                         * 是否保存历史由 Controller 和 Service
                         * 分别执行服务端控制。
                         */
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/compatibility/check"
                        ).permitAll()

                        /*
                         * 公开宿主版本及已审核兼容性声明。
                         */
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/dsh-versions",
                                "/api/v1/dsh-versions/*/compatibility"
                        ).permitAll()

                        /*
                         * 公开插件目录、插件详情、依赖声明及生态统计。
                         * 只开放 GET，不开放写操作。
                         */
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/plugins",
                                "/api/v1/plugins/*",
                                "/api/v1/plugins/*/dependencies",
                                "/api/v1/stats/overview",
                                "/api/v1/stats/constraints"
                        ).permitAll()

                        /*
                         * 管理员接口仍然要求 ADMIN。
                         */
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole("ADMIN")

                        .anyRequest()
                        .authenticated()
                )

                .exceptionHandling(exception -> exception

                        .authenticationEntryPoint(
                                (request, response, authException) -> {
                                    response.setStatus(401);
                                    response.setContentType(
                                            "application/json;charset=UTF-8"
                                    );
                                    response.getWriter().write(
                                            """
                                            {"code":401,"message":"未登录或登录凭证无效","data":null}
                                            """
                                    );
                                }
                        )

                        .accessDeniedHandler(
                                (request, response, accessDeniedException) -> {
                                    response.setStatus(403);
                                    response.setContentType(
                                            "application/json;charset=UTF-8"
                                    );
                                    response.getWriter().write(
                                            """
                                            {"code":403,"message":"无权访问该资源","data":null}
                                            """
                                    );
                                }
                        )
                )

                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }
}