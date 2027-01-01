package com.techmas.goal_tracker.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Set;

// Asks for a password before any page or API answers, using the browser's
// built-in login box (HTTP Basic). Any username is accepted.
// Set APP_PASSWORD to turn it on. Without it (on your laptop) nothing is asked.
@Component
public class PasswordFilter extends OncePerRequestFilter {

    private static final Set<String> READ_ONLY = Set.of("GET", "HEAD", "OPTIONS");

    private final byte[] password;

    public PasswordFilter(@Value("${APP_PASSWORD:}") String password) {
        this.password = password.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // The health check stays open, so a monitor can call it. It only says UP or DOWN.
        boolean healthCheck = ("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()))
                && "/actuator/health".equals(request.getRequestURI());
        return password.length == 0 || healthCheck;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        if (!hasPassword(request.getHeader(HttpHeaders.AUTHORIZATION))) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"Goal Tracker\", charset=\"UTF-8\"");
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        // The browser sends the password by itself, even when another website
        // submits a form to this app. So changes from other websites are refused.
        if (!READ_ONLY.contains(request.getMethod()) && "cross-site".equals(request.getHeader("Sec-Fetch-Site"))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        chain.doFilter(request, response);
    }

    // The header looks like "Basic " + base64("username:password").
    private boolean hasPassword(String header) {
        if (header == null || !header.regionMatches(true, 0, "Basic ", 0, 6)) {
            return false;
        }
        try {
            String pair = new String(Base64.getDecoder().decode(header.substring(6).trim()), StandardCharsets.UTF_8);
            int colon = pair.indexOf(':');
            // isEqual takes the same time however much of the password matches.
            return colon >= 0
                    && MessageDigest.isEqual(password, pair.substring(colon + 1).getBytes(StandardCharsets.UTF_8));
        } catch (IllegalArgumentException notBase64) {
            return false;
        }
    }
}
