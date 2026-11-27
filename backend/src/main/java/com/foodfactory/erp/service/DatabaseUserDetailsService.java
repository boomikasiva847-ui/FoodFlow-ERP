package com.foodfactory.erp.service;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {
    private final JdbcTemplate db;

    public DatabaseUserDetailsService(JdbcTemplate db) { this.db = db; }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        try {
            return db.queryForObject(
                "select username,password_hash,role,active from app_users where lower(username)=lower(?)",
                (rs, rowNum) -> {
                    User.UserBuilder builder = User.withUsername(rs.getString("username"))
                        .password(rs.getString("password_hash"))
                        .roles(rs.getString("role"));
                    if (!rs.getBoolean("active")) builder.disabled(true);
                    return builder.build();
                }, username);
        } catch (EmptyResultDataAccessException ex) {
            throw new UsernameNotFoundException("Invalid username or password.");
        }
    }
}
