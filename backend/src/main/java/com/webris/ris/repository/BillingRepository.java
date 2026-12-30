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
    @org.springframework.data.jpa.repository.Query(
            value = "SELECT b FROM Billing b JOIN FETCH b.study s JOIN FETCH s.patient LEFT JOIN s.branch br " +
                    "WHERE s.center.id = :centerId AND (br.id = :branchId OR (:includeUnassigned = true AND br IS NULL))",
            countQuery = "SELECT COUNT(b) FROM Billing b JOIN b.study s LEFT JOIN s.branch br " +
                    "WHERE s.center.id = :centerId AND (br.id = :branchId OR (:includeUnassigned = true AND br IS NULL))")
    org.springframework.data.domain.Page<Billing> findPageByCenterAndBranch(
            @org.springframework.data.repository.query.Param("centerId") Long centerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            @org.springframework.data.repository.query.Param("includeUnassigned") boolean includeUnassigned,
            org.springframework.data.domain.Pageable pageable);

    org.springframework.data.domain.Page<Billing> findPageByCenterId(
            @org.springframework.data.repository.query.Param("centerId") Long centerId,
            org.springframework.data.domain.Pageable pageable);

    /** [branchId (null = main/unassigned), paymentMode, bills, gross, discount, net] for a date range */
    @org.springframework.data.jpa.repository.Query(
            "SELECT br.id, b.paymentMode, COUNT(b), COALESCE(SUM(b.amount), 0), COALESCE(SUM(b.discount), 0), " +
            "COALESCE(SUM(b.netAmount), 0) FROM Billing b JOIN b.study s LEFT JOIN s.branch br " +
            "WHERE s.center.id = :centerId AND b.createdAt BETWEEN :from AND :to GROUP BY br.id, b.paymentMode")
    List<Object[]> collectionByBranch(@org.springframework.data.repository.query.Param("centerId") Long centerId,
                                      @org.springframework.data.repository.query.Param("from") java.time.LocalDateTime from,
                                      @org.springframework.data.repository.query.Param("to") java.time.LocalDateTime to);
}
