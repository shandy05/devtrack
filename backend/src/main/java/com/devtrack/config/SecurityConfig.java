
package com.devtrack.config;

import com.devtrack.repository.UserRepository;

import jakarta.servlet.DispatcherType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;

import static org.springframework.security.config.Customizer.withDefaults;

@Configuration
public class SecurityConfig {

        @Bean
        public SecurityFilterChain securityFilterChain(
                        HttpSecurity http,
                        UserRepository userRepository) throws Exception {

                http

                                // ==========================================
                                // STATELESS SECURITY
                                // ==========================================

                                .csrf(AbstractHttpConfigurer::disable)

                                .httpBasic(AbstractHttpConfigurer::disable)

                                .formLogin(AbstractHttpConfigurer::disable)

                                .sessionManagement(session -> session.sessionCreationPolicy(
                                                SessionCreationPolicy.STATELESS))

                                // ==========================================
                                // ENDPOINT AUTHORIZATION
                                // ==========================================

                                .authorizeHttpRequests(auth -> auth

                                                // Public error dispatch.

                                                .dispatcherTypeMatchers(
                                                                DispatcherType.ERROR)
                                                .permitAll()

                                                // Authentication endpoints.

                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/auth/register",
                                                                "/api/auth/login")
                                                .permitAll()

                                                // Health.

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/actuator/health",
                                                                "/actuator/health/**")
                                                .permitAll()

                                                // Current user.

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/users/me")
                                                .authenticated()

                                                // Dashboard statistics.

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/dashboard/stats")
                                                .authenticated()

                                                // ==================================
                                                // ADMINISTRATION
                                                // ==================================

                                                // User directory.

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/admin/users")
                                                .authenticated()

                                                // Change user role.

                                                .requestMatchers(
                                                                HttpMethod.PATCH,
                                                                "/api/admin/users/*/role")
                                                .authenticated()

                                                // Enable or disable account.

                                                .requestMatchers(
                                                                HttpMethod.PATCH,
                                                                "/api/admin/users/*/status")
                                                .authenticated()

                                                // NEW: Read audit history.

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/admin/audit-logs")
                                                .authenticated()

                                                // ==================================
                                                // PROJECTS
                                                // ==================================

                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/projects")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/projects",
                                                                "/api/projects/*")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.PUT,
                                                                "/api/projects/*")
                                                .authenticated()

                                                // ==================================
                                                // PROJECT MEMBERS
                                                // ==================================

                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/projects/*/members")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/projects/*/members")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.DELETE,
                                                                "/api/projects/*/members/*")
                                                .authenticated()

                                                // ==================================
                                                // DEFECTS
                                                // ==================================

                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/projects/*/defects")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/projects/*/defects")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.PUT,
                                                                "/api/projects/*/defects/*/assignee")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.PATCH,
                                                                "/api/projects/*/defects/*/status")
                                                .authenticated()

                                                // Defect activity history.

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/projects/*/defects/*/activities")
                                                .authenticated()

                                                // ==================================
                                                // DEFECT COMMENTS
                                                // ==================================

                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/projects/*/defects/*/comments")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/projects/*/defects/*/comments")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.PUT,
                                                                "/api/projects/*/defects/*/comments/*")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.DELETE,
                                                                "/api/projects/*/defects/*/comments/*")
                                                .authenticated()

                                                // ==================================
                                                // RELEASES
                                                // ==================================

                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/projects/*/releases")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/projects/*/releases",
                                                                "/api/projects/*/releases/*")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.PUT,
                                                                "/api/projects/*/releases/*")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.PATCH,
                                                                "/api/projects/*/releases/*/status")
                                                .authenticated()

                                                // ==================================
                                                // RELEASE DEFECT ASSOCIATIONS
                                                // ==================================

                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/projects/*/releases/*/defects")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/projects/*/releases/*/defects")
                                                .authenticated()

                                                .requestMatchers(
                                                                HttpMethod.DELETE,
                                                                "/api/projects/*/releases/*/defects/*")
                                                .authenticated()

                                                // ==================================
                                                // RELEASE READINESS
                                                // ==================================

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/projects/*/releases/*/readiness",
                                                                "/api/projects/*/releases/*/readiness/blockers")
                                                .authenticated()

                                                // Deny all unlisted APIs.

                                                .anyRequest()
                                                .denyAll())

                                // ==========================================
                                // JWT AUTHENTICATION
                                // ==========================================

                                .oauth2ResourceServer(oauth2 -> oauth2.jwt(withDefaults()))

                                // ==========================================
                                // DISABLED ACCOUNT PROTECTION
                                // ==========================================

                                .addFilterAfter(
                                                new ActiveUserJwtFilter(
                                                                userRepository),
                                                BearerTokenAuthenticationFilter.class);

                return http.build();
        }
}
