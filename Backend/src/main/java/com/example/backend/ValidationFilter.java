package com.example.backend;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
@Order(3)
public class ValidationFilter extends OncePerRequestFilter {
    // Bad data is only blocked when the server has VALIDATION_ENFORCE=true. Otherwise it is printed in the log.
    private static final boolean ENFORCE = "true".equalsIgnoreCase(System.getenv("VALIDATION_ENFORCE"));
    private static final int MAX_BYTES = 1_000_000;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String m = request.getMethod();
        String p = request.getRequestURI();
        String type = request.getContentType();
        boolean json = type != null && type.toLowerCase().contains("json");
        return !(m.equals("POST") || m.equals("PUT")) || !p.startsWith("/api/") || !json
                || request.getContentLengthLong() > MAX_BYTES
                || p.endsWith("/login") || p.endsWith("/change-password") || p.endsWith("/reset-password")
                || p.startsWith("/api/audit-logs") || p.startsWith("/api/backup");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        byte[] body = request.getInputStream().readAllBytes();
        List<String> problems = RequestRules.check(request.getRequestURI(), new String(body, StandardCharsets.UTF_8));
        if (!problems.isEmpty()) {
            if (ENFORCE) {
                response.setStatus(400);
                response.setContentType("text/plain;charset=UTF-8");
                response.getOutputStream().write(String.join("\n", problems).getBytes(StandardCharsets.UTF_8));
                return;
            }
            System.out.println("VALIDATION (not enforced): " + request.getRequestURI() + " -> " + problems);
        }
        chain.doFilter(new CachedBodyRequest(request, body), response);
    }

    private static class CachedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public boolean isFinished() { return in.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) { }
                @Override public int read() { return in.read(); }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
