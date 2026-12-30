package com.webris.ris.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * One-time move to the storage options with 10 free days (1 month is now a paid option):
 * centers on the old free month go to the free 10 days.
 * Recorded in app_migrations so it never runs twice.
 */
@Slf4j
@Component
@Order(50)
@RequiredArgsConstructor
public class StorageRetentionMigration implements ApplicationRunner {

    private static final String ID = "storage-retention-10-days";

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS app_migrations (id VARCHAR(80) PRIMARY KEY, done_at DATETIME)");
            // The 12 / 15 month options were dropped again: centres on them go back to 1 year
            int back = jdbc.update("UPDATE centers SET storage_retention = 'YEAR_1' WHERE storage_retention IN ('MONTH_12','MONTH_15')");
            if (back > 0) log.info("{} center(s) moved from 12/15 months back to 1 year storage", back);
            Integer done = jdbc.queryForObject("SELECT COUNT(*) FROM app_migrations WHERE id = ?", Integer.class, ID);
            if (done != null && done > 0) return;
            int free = jdbc.update("UPDATE centers SET storage_retention = 'DAYS_10' WHERE storage_retention = 'MONTH_1' OR storage_retention IS NULL");
            jdbc.update("INSERT INTO app_migrations (id, done_at) VALUES (?, NOW())", ID);
            log.info("Storage options updated: {} center(s) moved to the free 10 days", free);
        } catch (Exception e) {
            log.warn("Storage retention migration did not run: {}", e.getMessage());
        }
    }
}
