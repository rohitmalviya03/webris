package com.webris.ris.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * One-time move to the new storage options (10 days free; 1, 3, 6, 12, 15 months paid):
 * centers on the old free month go to the free 10 days, "1 year" becomes "12 months" with its price.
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
            Integer done = jdbc.queryForObject("SELECT COUNT(*) FROM app_migrations WHERE id = ?", Integer.class, ID);
            if (done != null && done > 0) return;
            int free = jdbc.update("UPDATE centers SET storage_retention = 'DAYS_10' WHERE storage_retention = 'MONTH_1' OR storage_retention IS NULL");
            int year = jdbc.update("UPDATE centers SET storage_retention = 'MONTH_12' WHERE storage_retention = 'YEAR_1'");
            // keep the price already set for 1 year as the 12-month price
            jdbc.update("INSERT INTO plan_prices (code, monthly_price, updated_at) "
                    + "SELECT 'STORAGE_MONTH_12', monthly_price, NOW() FROM plan_prices WHERE code = 'STORAGE_YEAR_1' "
                    + "AND NOT EXISTS (SELECT 1 FROM plan_prices WHERE code = 'STORAGE_MONTH_12')");
            jdbc.update("INSERT INTO app_migrations (id, done_at) VALUES (?, NOW())", ID);
            log.info("Storage options updated: {} center(s) to free 10 days, {} from 1 year to 12 months", free, year);
        } catch (Exception e) {
            log.warn("Storage retention migration did not run: {}", e.getMessage());
        }
    }
}
