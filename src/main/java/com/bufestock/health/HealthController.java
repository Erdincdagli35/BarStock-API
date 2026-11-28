package com.bufestock.health;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {
    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/api/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("application", "BufeStock API");
        result.put("backend", "UP");
        result.put("timestamp", Instant.now().toString());
        try {
            String database = jdbcTemplate.queryForObject("select current_database()", String.class);
            result.put("database", "UP");
            result.put("databaseName", database);
            return ResponseEntity.ok(result);
        } catch (Exception ex) {
            result.put("database", "DOWN");
            result.put("error", "Database connection unavailable");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(result);
        }
    }
}