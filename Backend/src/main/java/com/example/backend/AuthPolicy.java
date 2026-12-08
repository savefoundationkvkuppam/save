package com.example.backend;

import java.util.Set;

/** Who may do what. Edit the lists below to change the rules. */
public final class AuthPolicy {
    private AuthPolicy() {}

    public static final Set<String> EDIT_ROLES = Set.of(
            "block integrator", "accountant", "computer operator");

    public static final Set<String> ADMIN_ROLES = Set.of(
            "ict team", "ceo login", "cfo login");

    public static final String[] ADMIN_WRITE = {
            "/api/add-users", "/api/login-details", "/api/password-others",
            "/api/transaction-locks", "/api/auto-journal-locks", "/api/temp-journal-locks"};

    public static final String[] ADMIN_READ = {"/api/audit-logs", "/api/backup"};

    public static final String[] WORKFLOW = {
            "/api/data-entry-extension", "/api/request-edit-transactions", "/api/meeting-date-change",
            "/api/change-meeting-date", "/api/dig-rc-approval", "/api/sb-account-approvals",
            "/api/sb-account-statuses", "/api/defunct-group-rc", "/api/defunct-groups",
            "/api/mark-dissolved-groups", "/api/member-loan-interest-rate", "/api/change-interest-rates-bank"};
       
    public static final String[] ADMIN_WRITE = {
            "/api/add-users", "/api/login-details", "/api/password-others",
            "/api/transaction-locks", "/api/auto-journal-locks", "/api/temp-journal-locks",
            "/api/password-reset-requests"};

    public static final String[] ADMIN_READ = {"/api/audit-logs", "/api/backup", "/api/password-reset-requests"};
    private static boolean under(String path, String[] prefixes) {
        for (String p : prefixes) if (path.equals(p) || path.startsWith(p + "/")) return true;
        return false;
    }

    private static String norm(String role) {
        return role == null ? "" : role.trim().toLowerCase();
    }

    public static boolean allowed(String method, String path, String role) {
        String r = norm(role);
        boolean write = !(method.equals("GET") || method.equals("HEAD"));
        if (under(path, ADMIN_READ)) return ADMIN_ROLES.contains(r);
        if (!write) return true;
        if (path.equals("/api/login-details/change-password")) return true;
        if (under(path, ADMIN_WRITE)) return ADMIN_ROLES.contains(r);
        if (under(path, WORKFLOW)) return true;
        return EDIT_ROLES.contains(r);
    }
}
