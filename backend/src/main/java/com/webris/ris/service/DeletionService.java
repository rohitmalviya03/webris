package com.webris.ris.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.webris.ris.dto.request.DeletionRequestCreate;
import com.webris.ris.dto.response.DeletionRequestResponse;
import com.webris.ris.entity.*;
import com.webris.ris.enums.DeletionRequestStatus;
import com.webris.ris.enums.DeletionTarget;
import com.webris.ris.enums.Role;
import com.webris.ris.enums.StudyStatus;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.*;
import com.webris.ris.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Permanent deletion of patients, studies and reports.
 * Only a CENTER_ADMIN deletes; other center users raise a request that the admin approves or rejects.
 * Every deletion writes an audit log entry holding a copy of the deleted data.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DeletionService {

    private final PatientRepository patientRepository;
    private final StudyRepository studyRepository;
    private final ReportRepository reportRepository;
    private final BillingRepository billingRepository;
    private final UserRepository userRepository;
    private final DeletionRequestRepository requestRepository;
    private final OrthancService orthancService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    /** Result of a deletion, returned to the admin. */
    public record DeletionResult(String deleted, int studies, int reports, int bills, int imageStudiesRemoved) {}

    // ── Direct deletion (center admin) ───────────────────────────────────────

    @Transactional
    public DeletionResult delete(DeletionTarget type, Long id, String reason, boolean deleteImages, UserPrincipal admin) {
        requireAdmin(admin);
        Counter c = new Counter();
        String label = switch (type) {
            case PATIENT -> deletePatient(loadPatient(id, admin.getCenterId()), reason, deleteImages, admin, c);
            case STUDY -> deleteStudy(loadStudy(id, admin.getCenterId()), reason, deleteImages, admin, c);
            case REPORT -> deleteReport(loadReport(id, admin.getCenterId()), reason, admin, c);
        };
        // Close any open requests for the same record
        closeOpenRequests(type, id, admin, "Deleted by center admin");
        scheduleImageDeletion(c.orthancIds);
        return new DeletionResult(label, c.studies, c.reports, c.bills, c.orthancIds.size());
    }

    private String deletePatient(Patient p, String reason, boolean deleteImages, UserPrincipal admin, Counter c) {
        String label = patientLabel(p);
        List<Study> studies = studyRepository.findByPatientId(p.getId());
        for (Study s : studies) {
            deleteStudy(s, reason + " (patient deleted)", deleteImages, admin, c);
        }
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("reason", reason);
        snap.put("patientCode", p.getPatientCode());
        snap.put("fullName", p.getFullName());
        snap.put("age", p.getAge());
        snap.put("gender", p.getGender());
        snap.put("mobile", p.getMobile());
        snap.put("email", p.getEmail());
        snap.put("address", p.getAddress());
        snap.put("dateOfBirth", p.getDateOfBirth());
        snap.put("referringDoctor", p.getReferringDoctor());
        snap.put("createdAt", p.getCreatedAt());
        snap.put("studiesDeleted", studies.size());
        audit(admin, "DELETE_PATIENT", "PATIENT", p.getId(), snap);
        patientRepository.delete(p);
        log.info("Patient {} deleted by user {}", p.getId(), admin.getId());
        return label;
    }

    private String deleteStudy(Study s, String reason, boolean deleteImages, UserPrincipal admin, Counter c) {
        String label = studyLabel(s);
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("reason", reason);
        snap.put("labNo", s.getLabNo());
        snap.put("patient", s.getPatient() != null ? patientLabel(s.getPatient()) : null);
        snap.put("studyDescription", s.getStudyDescription());
        snap.put("modality", s.getModality());
        snap.put("bodyPart", s.getBodyPart());
        snap.put("status", s.getStatus());
        snap.put("referringDoctor", s.getReferringDoctor());
        snap.put("clinicalHistory", s.getClinicalHistory());
        snap.put("studyInstanceUid", s.getStudyInstanceUid());
        snap.put("orthancStudyId", s.getOrthancStudyId());
        snap.put("createdAt", s.getCreatedAt());

        reportRepository.findByStudyId(s.getId()).ifPresent(r -> {
            snap.put("report", reportSnapshot(r));
            reportRepository.delete(r);
            c.reports++;
        });
        billingRepository.findByStudyId(s.getId()).ifPresent(b -> {
            Map<String, Object> bill = new LinkedHashMap<>();
            bill.put("invoiceNo", b.getInvoiceNo());
            bill.put("amount", b.getAmount());
            bill.put("discount", b.getDiscount());
            bill.put("tax", b.getTax());
            bill.put("netAmount", b.getNetAmount());
            bill.put("paymentMode", b.getPaymentMode());
            bill.put("paymentStatus", b.getPaymentStatus());
            bill.put("paymentDate", b.getPaymentDate());
            snap.put("billing", bill);
            billingRepository.delete(b);
            c.bills++;
        });

        boolean removeImages = deleteImages && s.getOrthancStudyId() != null && !s.getOrthancStudyId().isBlank();
        if (removeImages) c.orthancIds.add(s.getOrthancStudyId());
        snap.put("imagesDeleted", removeImages);

        audit(admin, "DELETE_STUDY", "STUDY", s.getId(), snap);
        studyRepository.delete(s);
        c.studies++;
        closeOpenRequests(DeletionTarget.STUDY, s.getId(), admin, "Deleted with its patient or by center admin");
        return label;
    }

    private String deleteReport(Report r, String reason, UserPrincipal admin, Counter c) {
        Study s = r.getStudy();
        String label = "Report for " + studyLabel(s);
        Map<String, Object> snap = reportSnapshot(r);
        snap.put("reason", reason);
        snap.put("labNo", s.getLabNo());
        audit(admin, "DELETE_REPORT", "REPORT", r.getId(), snap);
        reportRepository.delete(r);
        c.reports++;

        // The study goes back to the worklist so it can be reported again
        if (s.getAssignedDoctor() != null) {
            s.setStatus(StudyStatus.ASSIGNED);
        } else if (s.getOrthancStudyId() != null && !s.getOrthancStudyId().isBlank()) {
            s.setStatus(StudyStatus.IMAGE_AVAILABLE);
        } else {
            s.setStatus(StudyStatus.READY_FOR_SCAN);
        }
        studyRepository.save(s);
        return label;
    }

    // ── Requests (other center users) ────────────────────────────────────────

    @Transactional
    public DeletionRequestResponse createRequest(DeletionRequestCreate req, UserPrincipal caller) {
        if (caller.getCenterId() == null) throw new AccessDeniedException("Center users only");
        String label = switch (req.getTargetType()) {
            case PATIENT -> patientLabel(loadPatient(req.getTargetId(), caller.getCenterId()));
            case STUDY -> studyLabel(loadStudy(req.getTargetId(), caller.getCenterId()));
            case REPORT -> "Report for " + studyLabel(loadReport(req.getTargetId(), caller.getCenterId()).getStudy());
        };
        if (requestRepository.existsByTargetTypeAndTargetIdAndStatus(
                req.getTargetType(), req.getTargetId(), DeletionRequestStatus.PENDING)) {
            throw new IllegalArgumentException("A deletion request for this record is already pending.");
        }
        User user = userRepository.findById(caller.getId()).orElse(null);
        DeletionRequest saved = requestRepository.save(DeletionRequest.builder()
                .centerId(caller.getCenterId())
                .targetType(req.getTargetType())
                .targetId(req.getTargetId())
                .targetLabel(label)
                .reason(req.getReason().trim())
                .requestedById(caller.getId())
                .requestedByName(user != null ? user.getFullName() : null)
                .build());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<DeletionRequestResponse> listForCenter(Long centerId, DeletionRequestStatus status) {
        List<DeletionRequest> list = status == null
                ? requestRepository.findByCenterIdOrderByCreatedAtDesc(centerId)
                : requestRepository.findByCenterIdAndStatusOrderByCreatedAtDesc(centerId, status);
        return list.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<DeletionRequestResponse> listMine(Long userId) {
        return requestRepository.findByRequestedByIdOrderByCreatedAtDesc(userId).stream()
                .limit(50).map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public long pendingCount(Long centerId) {
        return requestRepository.countByCenterIdAndStatus(centerId, DeletionRequestStatus.PENDING);
    }

    @Transactional
    public DeletionResult approve(Long requestId, String note, boolean deleteImages, UserPrincipal admin) {
        requireAdmin(admin);
        DeletionRequest r = pending(requestId, admin.getCenterId());
        String reason = r.getReason() + " (requested by " + Optional.ofNullable(r.getRequestedByName()).orElse("user")
                + (note != null && !note.isBlank() ? "; admin note: " + note.trim() : "") + ")";
        DeletionResult result = delete(r.getTargetType(), r.getTargetId(), reason, deleteImages, admin);
        r.setStatus(DeletionRequestStatus.APPROVED);
        r.setReviewedById(admin.getId());
        r.setReviewedAt(LocalDateTime.now());
        r.setReviewNote(note);
        requestRepository.save(r);
        return result;
    }

    @Transactional
    public DeletionRequestResponse reject(Long requestId, String note, UserPrincipal admin) {
        requireAdmin(admin);
        DeletionRequest r = pending(requestId, admin.getCenterId());
        r.setStatus(DeletionRequestStatus.REJECTED);
        r.setReviewedById(admin.getId());
        r.setReviewedAt(LocalDateTime.now());
        r.setReviewNote(note);
        return toResponse(requestRepository.save(r));
    }

    @Transactional
    public void cancel(Long requestId, UserPrincipal caller) {
        DeletionRequest r = requestRepository.findById(requestId)
                .filter(x -> Objects.equals(x.getRequestedById(), caller.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Deletion request", "id", requestId));
        if (r.getStatus() != DeletionRequestStatus.PENDING) {
            throw new IllegalArgumentException("Only pending requests can be cancelled.");
        }
        r.setStatus(DeletionRequestStatus.CANCELLED);
        r.setReviewedAt(LocalDateTime.now());
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private static class Counter {
        int studies;
        int reports;
        int bills;
        final List<String> orthancIds = new ArrayList<>();
    }

    /** Remove images from Orthanc only after the database changes are committed. */
    private void scheduleImageDeletion(List<String> orthancIds) {
        if (orthancIds.isEmpty()) return;
        List<String> ids = List.copyOf(orthancIds);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    ids.forEach(orthancService::deleteStudy);
                }
            });
        } else {
            ids.forEach(orthancService::deleteStudy);
        }
    }

    private void requireAdmin(UserPrincipal u) {
        if (u == null || !Role.CENTER_ADMIN.name().equals(u.getRole()) || u.getCenterId() == null) {
            throw new AccessDeniedException("Only the center admin can delete records");
        }
    }

    private DeletionRequest pending(Long id, Long centerId) {
        DeletionRequest r = requestRepository.findById(id)
                .filter(x -> x.getCenterId().equals(centerId))
                .orElseThrow(() -> new ResourceNotFoundException("Deletion request", "id", id));
        if (r.getStatus() != DeletionRequestStatus.PENDING) {
            throw new IllegalArgumentException("This request has already been " + r.getStatus().name().toLowerCase() + ".");
        }
        return r;
    }

    private void closeOpenRequests(DeletionTarget type, Long id, UserPrincipal admin, String note) {
        for (DeletionRequest r : requestRepository.findByTargetTypeAndTargetIdAndStatus(type, id, DeletionRequestStatus.PENDING)) {
            r.setStatus(DeletionRequestStatus.APPROVED);
            r.setReviewedById(admin.getId());
            r.setReviewedAt(LocalDateTime.now());
            if (r.getReviewNote() == null) r.setReviewNote(note);
            requestRepository.save(r);
        }
    }

    private Patient loadPatient(Long id, Long centerId) {
        Patient p = patientRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", id));
        if (p.getCenter() == null || !p.getCenter().getId().equals(centerId)) {
            throw new ResourceNotFoundException("Patient", "id", id);
        }
        return p;
    }

    private Study loadStudy(Long id, Long centerId) {
        Study s = studyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Study", "id", id));
        if (s.getCenter() == null || !s.getCenter().getId().equals(centerId)) {
            throw new ResourceNotFoundException("Study", "id", id);
        }
        return s;
    }

    private Report loadReport(Long id, Long centerId) {
        Report r = reportRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Report", "id", id));
        Study s = r.getStudy();
        if (s == null || s.getCenter() == null || !s.getCenter().getId().equals(centerId)) {
            throw new ResourceNotFoundException("Report", "id", id);
        }
        return r;
    }

    private static String patientLabel(Patient p) {
        return "Patient " + Optional.ofNullable(p.getPatientCode()).orElse("#" + p.getId())
                + " · " + Optional.ofNullable(p.getFullName()).orElse("");
    }

    private static String studyLabel(Study s) {
        String patient = s.getPatient() != null ? " · " + s.getPatient().getFullName() : "";
        return "Study " + s.getLabNo() + " · " + s.getStudyDescription() + patient;
    }

    private static Map<String, Object> reportSnapshot(Report r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("reportId", r.getId());
        m.put("status", r.getStatus());
        m.put("clinicalHistory", r.getClinicalHistory());
        m.put("findings", r.getFindings());
        m.put("impression", r.getImpression());
        m.put("conclusion", r.getConclusion());
        m.put("recommendations", r.getRecommendations());
        m.put("submittedAt", r.getSubmittedAt());
        m.put("approvedAt", r.getApprovedAt());
        return m;
    }

    private void audit(UserPrincipal admin, String action, String type, Long id, Map<String, Object> data) {
        String json;
        try {
            json = objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            json = String.valueOf(data);
        }
        auditService.log(admin.getId(), action, type, id, json);
    }

    private DeletionRequestResponse toResponse(DeletionRequest r) {
        return DeletionRequestResponse.builder()
                .id(r.getId())
                .targetType(r.getTargetType())
                .targetId(r.getTargetId())
                .targetLabel(r.getTargetLabel())
                .reason(r.getReason())
                .status(r.getStatus())
                .requestedByName(r.getRequestedByName())
                .reviewNote(r.getReviewNote())
                .createdAt(r.getCreatedAt())
                .reviewedAt(r.getReviewedAt())
                .build();
    }
}
