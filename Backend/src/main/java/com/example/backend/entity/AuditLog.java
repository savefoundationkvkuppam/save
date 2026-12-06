package com.example.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "audit_logs")
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String createdAt;
    private String userId;
    private String method;
    private String path;
    private int status;
    private String ip;

    public AuditLog() {}

    public static AuditLog of(String userId, String method, String path, int status, String ip) {
        AuditLog a = new AuditLog();
        a.createdAt = LocalDateTime.now().toString();
        a.userId = userId;
        a.method = method;
        a.path = path != null && path.length() > 250 ? path.substring(0, 250) : path;
        a.status = status;
        a.ip = ip;
        return a;
    }

    public Long getId() { return id; }
    public String getCreatedAt() { return createdAt; }
    public String getUserId() { return userId; }
    public String getMethod() { return method; }
    public String getPath() { return path; }
    public int getStatus() { return status; }
    public String getIp() { return ip; }
}
