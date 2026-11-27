package com.foodfactory.erp.controller;

import com.foodfactory.erp.service.AuditService;
import com.foodfactory.erp.util.Values;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api")
public class AccountController {
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{4,40}$");
    private static final Set<String> ROLES = Set.of("ADMIN", "SALES", "PRODUCTION", "AUDITOR", "OWNER");
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final boolean demoAccountsEnabled;

    public AccountController(JdbcTemplate db, PasswordEncoder encoder, AuditService audit,
            @Value("${app.demo-accounts-enabled:false}") boolean demoAccountsEnabled) {
        this.db = db;
        this.encoder = encoder;
        this.audit = audit;
        this.demoAccountsEnabled = demoAccountsEnabled;
    }

    @GetMapping("/public/setup-status")
    public Map<String, Object> setupStatus() {
        int count = db.queryForObject("select count(*) from app_users where active=true", Integer.class);
        int demoCount = db.queryForObject("select count(*) from app_users where username in ('admin','sales','sales2','production','auditor','owner')", Integer.class);
        return Map.of("setupRequired", count == 0, "demoAccountsEnabled", demoAccountsEnabled && demoCount == 6);
    }

    /** First account is created once. It is the company administrator who owns the initial setup. */
    @PostMapping("/public/setup")
    @Transactional
    public Map<String, Object> setupCompany(@RequestBody Map<String, Object> p) {
        db.execute("select pg_advisory_xact_lock(730202611)");
        int count = db.queryForObject("select count(*) from app_users", Integer.class);
        if (count > 0) throw new ResponseStatusException(HttpStatus.CONFLICT,
            "Company setup is already complete. Ask an existing administrator to create your account.");

        String company = Values.str(p.get("companyName"), "").trim();
        String fullName = Values.str(p.get("fullName"), "").trim();
        String username = Values.str(p.get("username"), "").trim();
        String password = Values.str(p.get("password"), "");
        if (company.length() < 2) throw new IllegalArgumentException("Enter your company name.");
        if (fullName.length() < 2) throw new IllegalArgumentException("Enter the administrator's full name.");
        if (!USERNAME.matcher(username).matches()) throw new IllegalArgumentException("Username must be 4–40 characters using letters, numbers, dot, underscore or hyphen.");
        validatePassword(password);

        db.update("insert into app_users(username,password_hash,full_name,role,created_by) values(?,?,?,'ADMIN','company-setup')",
            username, encoder.encode(password), fullName);
        db.update("insert into app_settings(setting_key,setting_value) values('seller_name',?) on conflict(setting_key) do update set setting_value=excluded.setting_value", company);
        audit.log(null, "INITIAL_SETUP", "COMPANY", company, null,
            Map.of("companyName", company, "administrator", username, "role", "ADMIN"));
        return Map.of("message", "Company setup completed. Sign in with your new administrator account.", "username", username);
    }

    @GetMapping("/admin/users")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> users() {
        return db.queryForList("select id,username,full_name,role,active,created_by,created_at from app_users order by created_at,username");
    }

    @PostMapping("/admin/users")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> createUser(@RequestBody Map<String, Object> p, Authentication auth) {
        String username = Values.str(p.get("username"), "").trim();
        String fullName = Values.str(p.get("fullName"), "").trim();
        String password = Values.str(p.get("password"), "");
        String role = Values.str(p.get("role"), "").trim().toUpperCase(Locale.ROOT);
        if (!USERNAME.matcher(username).matches()) throw new IllegalArgumentException("Username must be 4–40 characters using letters, numbers, dot, underscore or hyphen.");
        if (fullName.length() < 2) throw new IllegalArgumentException("Enter the employee's full name.");
        if (!ROLES.contains(role)) throw new IllegalArgumentException("Choose a valid role.");
        validatePassword(password);
        db.update("insert into app_users(username,password_hash,full_name,role,created_by) values(?,?,?,?,?)",
            username, encoder.encode(password), fullName, role, auth.getName());
        audit.log(auth, "CREATE", "USER", username, null, Map.of("username", username, "fullName", fullName, "role", role));
        return Map.of("message", "User account created. Share the temporary password securely.", "username", username, "role", role);
    }

    @PatchMapping("/admin/users/{username}/active")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> setUserActive(@PathVariable String username, @RequestBody Map<String, Object> p, Authentication auth) {
        boolean active = Boolean.parseBoolean(String.valueOf(p.getOrDefault("active", "true")));
        if (auth.getName().equalsIgnoreCase(username) && !active)
            throw new IllegalArgumentException("You cannot deactivate your own administrator account.");
        Integer admins = db.queryForObject("select count(*) from app_users where role='ADMIN' and active=true", Integer.class);
        Integer targetAdmins = db.queryForObject("select count(*) from app_users where lower(username)=lower(?) and role='ADMIN' and active=true", Integer.class, username);
        if (!active && targetAdmins > 0 && admins <= 1) throw new IllegalStateException("At least one active administrator must remain.");
        int updated = db.update("update app_users set active=? where lower(username)=lower(?)", active, username);
        if (updated == 0) throw new IllegalArgumentException("User account was not found.");
        audit.log(auth, active ? "ACTIVATE" : "DEACTIVATE", "USER", username, null, Map.of("active", active));
        return Map.of("message", active ? "User account activated." : "User account deactivated.");
    }

    private void validatePassword(String password) {
        if (password.length() < 10) throw new IllegalArgumentException("Password must contain at least 10 characters.");
        if (password.length() > 72) throw new IllegalArgumentException("Password must be no more than 72 characters.");
    }
}
