package com.webris.ris.repository;

import com.webris.ris.entity.Billing;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface BillingRepository extends JpaRepository<Billing, Long> {
    Optional<Billing> findByStudyId(Long studyId);
    Optional<Billing> findByInvoiceNo(String invoiceNo);
    List<Billing> findByStudyCenterId(Long centerId);
    List<Billing> findByStudyIdIn(List<Long> studyIds);

    @org.springframework.data.jpa.repository.Query(
            value = "SELECT b FROM Billing b JOIN FETCH b.study s JOIN FETCH s.patient WHERE s.center.id = :centerId",
            countQuery = "SELECT COUNT(b) FROM Billing b WHERE b.study.center.id = :centerId")
    org.springframework.data.domain.Page<Billing> findPageByCenterId(
            @org.springframework.data.repository.query.Param("centerId") Long centerId,
            org.springframework.data.domain.Pageable pageable);
}
