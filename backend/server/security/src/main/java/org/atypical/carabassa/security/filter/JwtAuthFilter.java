package org.atypical.carabassa.security.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.atypical.carabassa.core.model.Permission;
import org.atypical.carabassa.security.service.JwtService;
import org.atypical.carabassa.security.service.PersonalTokenService;
import org.atypical.carabassa.security.service.UserDetailsServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collection;
import java.util.List;

@Component
@ConditionalOnProperty(name = "carabassa.auth.enabled", havingValue = "true")
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(JwtAuthFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PersonalTokenService personalTokenService;

    @Autowired
    private UserDetailsServiceImpl userDetailsService;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            String token = authHeader.substring(BEARER_PREFIX.length());
            if (token.startsWith(PersonalTokenService.PREFIX)) {
                authenticatePersonalToken(token, request);
            } else {
                authenticateSession(token, request);
            }
        } else if (request.getParameter("token") != null) {
            // useful for images, videos, etc. Not for personal tokens: URLs end up in logs
            authenticateSession(request.getParameter("token"), request);
        }

        filterChain.doFilter(request, response);
    }

    /** Without the role of the user nor the authority of a session: SecurityConfiguration says what it can do. */
    private void authenticatePersonalToken(String token, HttpServletRequest request) {
        personalTokenService.findUsable(token).ifPresentOrElse(
                found -> authenticate(found.getUser().getUsername(),
                        found.isWritable() ? List.of(new SimpleGrantedAuthority(Permission.WRITE)) : List.of(), request),
                () -> logger.warn("Unknown or expired personal token, or its user is disabled"));
    }

    private void authenticateSession(String token, HttpServletRequest request) {
        try {
            String username = jwtService.extractUsername(token);

            if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                UserDetails userDetails = userDetailsService.loadUserByUsername(username);

                if (userDetails.isEnabled() && jwtService.isTokenValid(token, userDetails)) {
                    authenticate(userDetails, userDetails.getAuthorities(), request);
                } else {
                    logger.error("Token validation failed for user: {}", username);
                }
            }
        } catch (Exception e) {
            logger.error("JWT process failed: {}", e.getMessage());
            logger.debug("JWT validation exception", e);
        }
    }

    private void authenticate(Object user, Collection<? extends GrantedAuthority> authorities, HttpServletRequest request) {
        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(user, null, authorities);
        authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authToken);
    }

}
