package com.webris.ris.repository;

import com.webris.ris.entity.EmailLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmailLogRepository extends JpaRepository<EmailLog, Long> {
    List<EmailLog> findTop200ByOrderByCreatedAtDesc();
    List<EmailLog> findTop50ByCenterIdOrderByCreatedAtDesc(Long centerId);
}
