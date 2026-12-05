
package com.devtrack.config;

import com.devtrack.entity.AppUser;
import com.devtrack.repository.UserRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

public class ActiveUserJwtFilter
        extends OncePerRequestFilter {

    private final UserRepository userRepository;

    public ActiveUserJwtFilter(
            UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        Authentication authentication = SecurityContextHolder
                .getContext()
                .getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated() ||
                authentication instanceof AnonymousAuthenticationToken) {
            filterChain.doFilter(request, response);
            return;
        }

        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
            final Long userId;

            try {
                userId = Long.valueOf(
                        jwtAuthentication
                                .getToken()
                                .getSubject());

                if (userId <= 0) {
                    throw new NumberFormatException();
                }

            } catch (
                    NumberFormatException | NullPointerException exception) {
                reject(request, response);
                return;
            }

            Optional<AppUser> user = userRepository.findById(userId);

            if (user.isEmpty() ||
                    !user.get().isEnabled()) {
                reject(request, response);
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private void reject(
            HttpServletRequest request,
            HttpServletResponse response) throws IOException {

        SecurityContextHolder.clearContext();

        response.sendError(
                HttpServletResponse.SC_UNAUTHORIZED,
                "Account is disabled or unavailable");
    }
}
