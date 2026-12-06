package com.example.backend;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@Order(1)
public class AuthFilter extends OncePerRequestFilter {
    // Rules are only enforced when the server has AUTH_ENFORCE=true. Otherwise it just prints what it would block.
    private static final boolean ENFORCE = "true".equalsIgnoreCase(System.getenv("AUTH_ENFORCE"));

    private final TokenService tokens;

    public AuthFilter(TokenService tokens) {
        this.tokens = tokens;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String p = request.getRequestURI();
        return !p.startsWith("/api/") || request.getMethod().equals("OPTIONS") || p.equals("/api/login-details/login");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        TokenService.Claims claims = null;
        if (header != null && header.startsWith("Bearer ")) {
            claims = tokens.verify(header.substring(7).trim()).orElse(null);
        }
        if (claims != null) {
            request.setAttribute("authUser", claims.userId());
            request.setAttribute("authRole", claims.role());
        }

        String method = request.getMethod();
        String path = request.getRequestURI();
        if (claims == null) {
            if (ENFORCE) {
                reject(response, 401, "Please log in again.");
                return;
            }
            if (!method.equals("GET")) System.out.println("AUTH (not enforced): no valid login for " + method + " " + path);
        } else if (!AuthPolicy.allowed(method, path, claims.role())) {
            if (ENFORCE) {
                reject(response, 403, "Your role (" + claims.role() + ") is not allowed to do this.");
                return;
            }
            System.out.println("AUTH (not enforced): would block role '" + claims.role() + "' for " + method + " " + path);
        }
        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("text/plain;charset=UTF-8");
        response.getOutputStream().write(message.getBytes(StandardCharsets.UTF_8));
    }
}
