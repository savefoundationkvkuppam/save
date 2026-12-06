package com.example.backend;

import com.example.backend.entity.AuditLog;
import com.example.backend.repository.AuditLogRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

@Component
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
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } finally {
            try {
                String user = request.getHeader("X-User-Id");
                user = (user == null || user.isBlank()) ? "unknown" : URLDecoder.decode(user, StandardCharsets.UTF_8);
                String ip = request.getHeader("X-Forwarded-For");
                ip = (ip == null || ip.isBlank()) ? request.getRemoteAddr() : ip.split(",")[0].trim();
                repository.save(AuditLog.of(user, request.getMethod(), request.getRequestURI(), response.getStatus(), ip));
            } catch (Exception ignored) {
                // a logging problem must never break a real save
            }
        }
    }
}
