package com.cinema.config.security;

import com.cinema.modules.auth.entity.Role;
import com.cinema.modules.auth.security.JwtAuthenticationFilter;
import com.cinema.modules.auth.security.RestSecurityErrorHandler;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final int BCRYPT_STRENGTH = 12;

    private static final String[] PUBLIC_AUTH_ENDPOINTS = {
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/google",
            "/api/v1/auth/refresh-token",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password",
            "/api/v1/auth/verify-email"
    };

    private static final String[] PUBLIC_READ_ENDPOINTS = {
            "/api/v1/movies/**",
            "/api/v1/community/blog",
            "/api/v1/community/blog/*",
            "/api/v1/community/blog/*/comments",
            "/api/v1/fnb/**",
            "/api/v1/promotions/**",
            "/api/v1/cinemas/**",
            "/api/v1/halls/**",
            "/api/v1/seat-types/**",
            "/api/v1/showtimes/**",
            "/api/v1/ai/status"
    };

    private static final String[] PUBLIC_POST_ENDPOINTS = {
            "/api/v1/ai/chat"
    };

    private static final String[] STAFF_MANAGER_ONLY_ENDPOINTS = {
            "/api/v1/staff/check-in/undo"
    };

    private static final String[] PUBLIC_GATEWAY_CALLBACK_ENDPOINTS = {
            "/api/v1/payments/vnpay-ipn"
    };

    private static final String[] PUBLIC_ENDPOINTS = {
            "/ws/**",
            "/actuator/**"
    };

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(BCRYPT_STRENGTH);
    }

    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtAuthenticationFilterRegistration(
            JwtAuthenticationFilter jwtAuthenticationFilter) {
        FilterRegistrationBean<JwtAuthenticationFilter> filterRegistrationBean =
                new FilterRegistrationBean<>(jwtAuthenticationFilter);
        filterRegistrationBean.setEnabled(false);
        return filterRegistrationBean;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity httpSecurity,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            RestSecurityErrorHandler restSecurityErrorHandler) throws Exception {
        httpSecurity
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> {})
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptionHandling -> exceptionHandling
                        .authenticationEntryPoint(restSecurityErrorHandler)
                        .accessDeniedHandler(restSecurityErrorHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, PUBLIC_AUTH_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/movies/*/reviews/me").authenticated()
                        .requestMatchers(HttpMethod.GET, PUBLIC_READ_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_GATEWAY_CALLBACK_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST_ENDPOINTS).permitAll()
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers("/api/v1/admin/community/blog", "/api/v1/admin/community/blog/**")
                        .hasAuthority(Role.ADMIN)
                        .requestMatchers("/api/v1/admin/ai/**").hasAuthority(Role.ADMIN)
                        .requestMatchers("/api/v1/admin/**").hasAnyAuthority(Role.ADMIN, Role.MANAGER)
                        .requestMatchers(HttpMethod.POST, STAFF_MANAGER_ONLY_ENDPOINTS).hasAnyAuthority(Role.ADMIN, Role.MANAGER)
                        .requestMatchers("/api/v1/staff/**").hasAnyAuthority(Role.STAFF, Role.MANAGER, Role.ADMIN)
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return httpSecurity.build();
    }
}
