package com.foodfactory.erp.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DemoAccountSeeder implements CommandLineRunner {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final boolean enabled;

    public DemoAccountSeeder(JdbcTemplate db, PasswordEncoder encoder,
            @Value("${app.demo-accounts-enabled:false}") boolean enabled) {
        this.db = db;
        this.encoder = encoder;
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled || db.queryForObject("select count(*) from app_users", Integer.class) > 0) return;
        add("admin", "admin123", "Demo Administrator", "ADMIN");
        add("sales", "sales123", "Demo Salesman A", "SALES");
        add("sales2", "sales123", "Demo Salesman B", "SALES");
        add("production", "prod123", "Demo Production Supervisor", "PRODUCTION");
        add("auditor", "audit123", "Demo Auditor", "AUDITOR");
        add("owner", "owner123", "Demo Owner", "OWNER");
    }

    private void add(String username, String password, String fullName, String role) {
        db.update("insert into app_users(username,password_hash,full_name,role,created_by) values(?,?,?,?,?) on conflict(username) do nothing",
            username, encoder.encode(password), fullName, role, "system-demo-seed");
    }
}
