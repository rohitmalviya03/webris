package com.webris.ris.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The report approval step was removed: a submitted report is final.
 * Reports still waiting for approval are finalised, and rejected ones go back
 * to the radiologist as drafts. Runs at every startup; does nothing once clean.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ReportApprovalCleanup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ReportApprovalCleanup.class);
    private final JdbcTemplate jdbc;

    public ReportApprovalCleanup(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            int finalised = jdbc.update(
                    "UPDATE reports SET status = 'APPROVED', approved_at = COALESCE(approved_at, submitted_at, NOW()) " +
                    "WHERE status IN ('SUBMITTED', 'UNDER_REVIEW')");
            int studies = jdbc.update(
                    "UPDATE studies s JOIN reports r ON r.study_id = s.id SET s.status = 'APPROVED' " +
                    "WHERE r.status = 'APPROVED' AND s.status = 'REPORT_COMPLETED'");
            int drafts = jdbc.update("UPDATE reports SET status = 'DRAFT' WHERE status = 'REJECTED'");
            if (finalised + studies + drafts > 0) {
                log.info("Report approval removed: {} reports finalised, {} studies updated, {} rejected reports reopened as drafts",
                        finalised, studies, drafts);
            }
        } catch (Exception e) {
            log.error("Report approval cleanup failed: {}", e.getMessage());
        }
    }
}
