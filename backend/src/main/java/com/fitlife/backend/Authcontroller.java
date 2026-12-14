package com.fitlife.backend;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/auth")
public class Authcontroller {

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public Authcontroller(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    public record RegisterRequest(
        String fullName,
        String email,
        String password,
        Integer age,
        BigDecimal heightCm,
        BigDecimal weightKg
    ) {}

    public record LoginRequest(String email, String password) {}

    @PostMapping("/register")
    public ResponseEntity<?> register(
        @RequestBody(required = false) RegisterRequest body,
        HttpServletRequest request
    ) {
        if (body == null || isBlank(body.fullName()) || isBlank(body.email()) || isBlank(body.password())) {
            return error(HttpStatus.BAD_REQUEST, "Name, email and password are required.");
        }

        String fullName = body.fullName().trim();
        String email = normalizeEmail(body.email());
        String password = body.password();

        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            return error(HttpStatus.BAD_REQUEST, "Enter a valid email address.");
        }
        if (password.length() < 6) {
            return error(HttpStatus.BAD_REQUEST, "Password must contain at least 6 characters.");
        }
        if (body.age() != null && (body.age() < 1 || body.age() > 120)) {
            return error(HttpStatus.BAD_REQUEST, "Age must be between 1 and 120.");
        }
        if (body.heightCm() != null && body.heightCm().compareTo(BigDecimal.ZERO) <= 0) {
            return error(HttpStatus.BAD_REQUEST, "Height must be greater than zero.");
        }
        if (body.weightKg() != null && body.weightKg().compareTo(BigDecimal.ZERO) <= 0) {
            return error(HttpStatus.BAD_REQUEST, "Weight must be greater than zero.");
        }

        try {
            jdbcTemplate.update(
                "INSERT INTO users (full_name, email, password, age, height_cm, weight_kg) VALUES (?, ?, ?, ?, ?, ?)",
                fullName,
                email,
                passwordEncoder.encode(password),
                body.age(),
                body.heightCm(),
                body.weightKg()
            );
        } catch (DuplicateKeyException ex) {
            return error(HttpStatus.CONFLICT, "An account with this email already exists.");
        }

        Integer userId = jdbcTemplate.queryForObject(
            "SELECT user_id FROM users WHERE email = ?",
            Integer.class,
            email
        );

        startUserSession(request, userId, fullName, email);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("message", "Account created successfully.");
        response.put("user", publicUser(userId));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(
        @RequestBody(required = false) LoginRequest body,
        HttpServletRequest request
    ) {
        if (body == null || isBlank(body.email()) || isBlank(body.password())) {
            return error(HttpStatus.BAD_REQUEST, "Email and password are required.");
        }

        String email = normalizeEmail(body.email());
        List<Map<String, Object>> users = jdbcTemplate.queryForList(
            "SELECT user_id, full_name, email, password FROM users WHERE email = ? LIMIT 1",
            email
        );

        if (users.isEmpty()) {
            return error(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        Map<String, Object> user = users.get(0);
        Integer userId = ((Number) user.get("user_id")).intValue();
        String storedPassword = (String) user.get("password");
        String suppliedPassword = body.password();

        boolean passwordMatches = false;
        boolean storedAsBcrypt = isBcryptHash(storedPassword);

        if (storedPassword != null) {
            if (storedAsBcrypt) {
                try {
                    passwordMatches = passwordEncoder.matches(suppliedPassword, storedPassword);
                } catch (IllegalArgumentException ignored) {
                    passwordMatches = false;
                }
            } else {
                // Existing rows in the supplied SQL dump contain plain-text passwords.
                // Allow the first login, then immediately replace that value with BCrypt.
                passwordMatches = storedPassword.equals(suppliedPassword);
                if (passwordMatches) {
                    jdbcTemplate.update(
                        "UPDATE users SET password = ? WHERE user_id = ?",
                        passwordEncoder.encode(suppliedPassword),
                        userId
                    );
                }
            }
        }

        if (!passwordMatches) {
            return error(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        String fullName = user.get("full_name") == null ? "FitLife User" : user.get("full_name").toString();
        startUserSession(request, userId, fullName, email);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("message", "Login successful.");
        response.put("user", publicUser(userId));
        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    public ResponseEntity<?> currentUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Integer userId = getSessionUserId(session);
        if (userId == null) {
            return error(HttpStatus.UNAUTHORIZED, "You are not logged in.");
        }

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "SELECT user_id, full_name, email, age, height_cm, weight_kg FROM users WHERE user_id = ?",
            userId
        );
        if (rows.isEmpty()) {
            session.invalidate();
            return error(HttpStatus.UNAUTHORIZED, "User account was not found. Please log in again.");
        }

        return ResponseEntity.ok(Map.of("user", rows.get(0)));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        response.setHeader("Clear-Site-Data", "cache");
        return ResponseEntity.ok(Map.of("message", "Logged out successfully."));
    }

    private void startUserSession(HttpServletRequest request, Integer userId, String fullName, String email) {
        HttpSession oldSession = request.getSession(false);
        if (oldSession != null) {
            oldSession.invalidate();
        }

        HttpSession session = request.getSession(true);
        session.setAttribute("userId", userId);
        session.setAttribute("fullName", fullName);
        session.setAttribute("email", email);
    }

    private Map<String, Object> publicUser(Integer userId) {
        return jdbcTemplate.queryForMap(
            "SELECT user_id, full_name, email, age, height_cm, weight_kg FROM users WHERE user_id = ?",
            userId
        );
    }

    private Integer getSessionUserId(HttpSession session) {
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute("userId");
        return value instanceof Number ? ((Number) value).intValue() : null;
    }

    private boolean isBcryptHash(String value) {
        return value != null && (
            value.startsWith("$2a$") || value.startsWith("$2b$") || value.startsWith("$2y$")
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
