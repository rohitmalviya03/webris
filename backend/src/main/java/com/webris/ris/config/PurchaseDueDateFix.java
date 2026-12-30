package com.webris.ris.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Prepaid: a new-centre or plan-change invoice is due when it is issued. Invoices made before this rule had a due date
 * a week later; this sets them to their issue date. Safe to run on every start.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PurchaseDueDateFix implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        try {
            int n = jdbc.update("UPDATE plan_invoices SET due_date = issue_date WHERE status = 'UNPAID' "
                    + "AND source IN ('NEW_CENTER','PLAN_CHANGE') AND (due_date IS NULL OR due_date <> issue_date)");
            if (n > 0) log.info("Set the due date of {} unpaid purchase invoice(s) to their issue date", n);
        } catch (Exception e) {
            log.warn("Could not update purchase invoice due dates: {}", e.getMessage());
        }
    }
}
