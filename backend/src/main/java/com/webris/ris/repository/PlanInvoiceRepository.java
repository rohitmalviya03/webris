package com.webris.ris.repository;

import com.webris.ris.entity.PlanInvoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PlanInvoiceRepository extends JpaRepository<PlanInvoice, Long> {
    List<PlanInvoice> findByCenterIdOrderByIssueDateDescIdDesc(Long centerId);
    List<PlanInvoice> findTop300ByOrderByIdDesc();
    Optional<PlanInvoice> findByInvoiceNo(String invoiceNo);
    long countByInvoiceNoStartingWith(String prefix);
    List<PlanInvoice> findByCenterIdAndStatus(Long centerId, String status);
    Optional<PlanInvoice> findByRzpLinkId(String rzpLinkId);
}
