package com.example.backend;

import com.example.backend.entity.AuditLog;
import com.example.backend.repository.AuditLogRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(2)
public class AuditFilter extends OncePerRequestFilter {
    private final AuditLogRepository repository;

    public AuditFilter(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String m = request.getMethod();
        String p = request.getRequestURI();
        boolean writes = m.equals("POST") || m.equals("PUT") || m.equals("DELETE") || m.equals("PATCH");
        return !writes || !p.startsWith("/api/") || p.startsWith("/api/audit-logs") || p.endsWith("/login");
        return !p.startsWith("/api/") || request.getMethod().equals("OPTIONS")
                || p.equals("/api/login-details/login") || p.equals("/api/password-reset-requests/request");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } finally {
            try {
                Object fromToken = request.getAttribute("authUser");
                String user = fromToken != null ? fromToken.toString() : request.getHeader("X-User-Id");
                user = (user == null || user.isBlank()) ? "unknown" : user;
                String ip = request.getHeader("X-Forwarded-For");
                ip = (ip == null || ip.isBlank()) ? request.getRemoteAddr() : ip.split(",")[0].trim();
                repository.save(AuditLog.of(user, request.getMethod(), request.getRequestURI(), response.getStatus(), ip));
            } catch (Exception ignored) {
                // a logging problem must never break a real save
            }
        }
    }
}
