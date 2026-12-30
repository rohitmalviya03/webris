package com.webris.ris.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Hibernate creates MySQL ENUM(...) columns for @Enumerated(STRING) fields and
 * never widens them when new enum values are added (ddl-auto=update), so inserts
 * with a new value fail with "Data truncated for column ...". This converts every
 * ENUM column in the current schema to VARCHAR once, at startup, before any data
 * is written. Existing values are kept.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class EnumColumnFixer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EnumColumnFixer.class);
    private final JdbcTemplate jdbc;

    public EnumColumnFixer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            List<Map<String, Object>> cols = jdbc.queryForList(
                    "SELECT TABLE_NAME, COLUMN_NAME, IS_NULLABLE, COLUMN_DEFAULT FROM information_schema.COLUMNS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND DATA_TYPE = 'enum'");
            for (Map<String, Object> c : cols) {
                String table = String.valueOf(c.get("TABLE_NAME"));
                String col = String.valueOf(c.get("COLUMN_NAME"));
                boolean notNull = "NO".equalsIgnoreCase(String.valueOf(c.get("IS_NULLABLE")));
                Object def = c.get("COLUMN_DEFAULT");
                String sql = "ALTER TABLE `" + table + "` MODIFY `" + col + "` VARCHAR(50)"
                        + (notNull ? " NOT NULL" : " NULL")
                        + (def != null ? " DEFAULT '" + String.valueOf(def).replace("'", "''") + "'" : "");
                jdbc.execute(sql);
                log.info("Converted ENUM column {}.{} to VARCHAR(50)", table, col);
            }
        } catch (Exception e) {
            log.error("Could not convert ENUM columns to VARCHAR: {}", e.getMessage());
        }
    }
}
