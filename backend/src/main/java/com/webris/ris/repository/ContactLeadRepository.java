package com.webris.ris.repository;

import com.webris.ris.entity.ContactLead;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContactLeadRepository extends JpaRepository<ContactLead, Long> {
    List<ContactLead> findAllByOrderByCreatedAtDesc();
    List<ContactLead> findByStatusOrderByCreatedAtDesc(String status);
    long countByStatus(String status);
}
