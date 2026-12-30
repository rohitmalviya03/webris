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
 * The center admin can delete anything in the center; a branch manager can delete records of their own branch.
 * Other users raise a request. A request for a branch record goes to that branch's manager; the center admin
 * decides only requests with no branch manager (center-level records, or branches without an active manager).
 * Every decision needs a reason.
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
    private final BranchRepository branchRepository;
    private final com.webris.ris.security.StudyAccessGuard accessGuard;
    private final OrthancService orthancService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    /** Result of a deletion, returned to the admin. */
    public record DeletionResult(String deleted, int studies, int reports, int bills, int imageStudiesRemoved) {}

    // ── Direct deletion (center admin) ───────────────────────────────────────

    @Transactional
    public DeletionResult delete(DeletionTarget type, Long id, String reason, boolean deleteImages, UserPrincipal admin) {
        requireCanDelete(type, id, admin);
        return doDelete(type, id, reason, deleteImages, admin);
    }

    private DeletionResult doDelete(DeletionTarget type, Long id, String reason, boolean deleteImages, UserPrincipal admin) {
        Counter c = new Counter();
        String label = switch (type) {
            case PATIENT -> deletePatient(loadPatient(id, admin.getCenterId()), reason, deleteImages, admin, c);
            case STUDY -> deleteStudy(loadStudy(id, admin.getCenterId()), reason, deleteImages, admin, c);
            case REPORT -> deleteReport(loadReport(id, admin.getCenterId()), reason, admin, c);
        };
        // Close any open requests for the same record
        closeOpenRequests(type, id, admin, "Deleted by " + roleLabel(admin));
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
        if (Role.RADIOLOGIST.name().equals(caller.getRole()) && req.getTargetType() != DeletionTarget.REPORT) {
            throw new AccessDeniedException("Radiologists can only ask to delete a report");
        }
        // Branch users can only ask about records of their own branch (and radiologists about their own cases)
        String label = switch (req.getTargetType()) {
            case PATIENT -> patientLabel(loadPatient(req.getTargetId(), caller.getCenterId()));
            case STUDY -> {
                Study st = loadStudy(req.getTargetId(), caller.getCenterId());
                accessGuard.check(st, caller);
                yield studyLabel(st);
            }
            case REPORT -> {
                Study st = loadReport(req.getTargetId(), caller.getCenterId()).getStudy();
                accessGuard.check(st, caller);
                yield "Report for " + studyLabel(st);
            }
        };
        if (requestRepository.existsByTargetTypeAndTargetIdAndStatus(
                req.getTargetType(), req.getTargetId(), DeletionRequestStatus.PENDING)) {
            throw new IllegalArgumentException("A deletion request for this record is already pending.");
        }
        User user = userRepository.findById(caller.getId()).orElse(null);
        Long branchId = recordBranch(req.getTargetType(), req.getTargetId(), caller.getCenterId());
        if (branchId == null && req.getTargetType() == DeletionTarget.PATIENT
                && patientStudyBranches(req.getTargetId(), caller.getCenterId()).isEmpty()) {
            branchId = caller.getBranchId(); // patient with no studies: requester's branch
        }
        String branchName = branchId == null ? null
                : branchRepository.findById(branchId).map(Branch::getName).orElse(null);
        DeletionRequest saved = requestRepository.save(DeletionRequest.builder()
                .centerId(caller.getCenterId())
                .branchId(branchId)
                .branchName(branchName)
                .targetType(req.getTargetType())
                .targetId(req.getTargetId())
                .targetLabel(label)
                .reason(req.getReason().trim())
                .requestedById(caller.getId())
                .requestedByName(user != null ? user.getFullName() : null)
                .build());
        return toResponse(saved, managedBranches(caller.getCenterId()));
    }

    /** Requests this reviewer decides: a branch manager sees their branch, the center admin the rest. */
    @Transactional(readOnly = true)
    public List<DeletionRequestResponse> listForReviewer(UserPrincipal reviewer, DeletionRequestStatus status) {
        requireReviewer(reviewer);
        Set<Long> managed = managedBranches(reviewer.getCenterId());
        return reviewable(reviewer, managed).stream()
                .filter(r -> status == null || r.getStatus() == status)
                .map(r -> toResponse(r, managed)).toList();
    }

    @Transactional(readOnly = true)
    public List<DeletionRequestResponse> listMine(UserPrincipal caller) {
        Set<Long> managed = caller.getCenterId() == null ? Set.of() : managedBranches(caller.getCenterId());
        return requestRepository.findByRequestedByIdOrderByCreatedAtDesc(caller.getId()).stream()
                .limit(50).map(r -> toResponse(r, managed)).toList();
    }

    @Transactional(readOnly = true)
    public long pendingCount(UserPrincipal reviewer) {
        requireReviewer(reviewer);
        return reviewable(reviewer, managedBranches(reviewer.getCenterId())).stream()
                .filter(r -> r.getStatus() == DeletionRequestStatus.PENDING).count();
    }

    @Transactional
    public DeletionResult approve(Long requestId, String note, boolean deleteImages, UserPrincipal admin) {
        String why = requireNote(note);
        DeletionRequest r = pendingForReviewer(requestId, admin);
        String reason = r.getReason() + " (requested by " + Optional.ofNullable(r.getRequestedByName()).orElse("user")
                + "; " + roleLabel(admin) + " note: " + why + ")";
        markReviewed(r, admin, why);
        r.setStatus(DeletionRequestStatus.APPROVED);
        requestRepository.save(r);
        return doDelete(r.getTargetType(), r.getTargetId(), reason, deleteImages, admin);
    }

    @Transactional
    public DeletionRequestResponse reject(Long requestId, String note, UserPrincipal admin) {
        String why = requireNote(note);
        DeletionRequest r = pendingForReviewer(requestId, admin);
        r.setStatus(DeletionRequestStatus.REJECTED);
        markReviewed(r, admin, why);
        return toResponse(requestRepository.save(r), managedBranches(admin.getCenterId()));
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

    private static boolean isCenterAdmin(UserPrincipal u) {
        return u != null && Role.CENTER_ADMIN.name().equals(u.getRole()) && u.getCenterId() != null;
    }

    private static boolean isBranchManager(UserPrincipal u) {
        return u != null && Role.BRANCH_ADMIN.name().equals(u.getRole())
                && u.getCenterId() != null && u.getBranchId() != null;
    }

    private static String roleLabel(UserPrincipal u) {
        return isBranchManager(u) ? "branch manager" : "center admin";
    }

    private void requireReviewer(UserPrincipal u) {
        if (!isCenterAdmin(u) && !isBranchManager(u)) {
            throw new AccessDeniedException("Only the center admin or a branch manager can review deletions");
        }
    }

    /** Center admin: any record of the center. Branch manager: only records of their own branch. */
    private void requireCanDelete(DeletionTarget type, Long id, UserPrincipal u) {
        if (isCenterAdmin(u)) return;
        if (isBranchManager(u)) {
            Long branch = recordBranch(type, id, u.getCenterId());
            boolean studyLessPatient = type == DeletionTarget.PATIENT
                    && patientStudyBranches(id, u.getCenterId()).isEmpty();
            if (studyLessPatient || u.getBranchId().equals(branch)) return;
            throw new AccessDeniedException("This record belongs to another branch. Ask the center admin.");
        }
        throw new AccessDeniedException("Only the center admin or the branch manager can delete records");
    }

    private static String requireNote(String note) {
        if (note == null || note.isBlank()) {
            throw new IllegalArgumentException("Please give a reason for your decision.");
        }
        return note.trim();
    }

    private void markReviewed(DeletionRequest r, UserPrincipal reviewer, String note) {
        User u = userRepository.findById(reviewer.getId()).orElse(null);
        r.setReviewedById(reviewer.getId());
        r.setReviewedByName((u != null ? u.getFullName() : "User") + " (" + roleLabel(reviewer) + ")");
        r.setReviewedAt(LocalDateTime.now());
        r.setReviewNote(note);
    }

    /** Branches of this center that have an active branch manager. */
    private Set<Long> managedBranches(Long centerId) {
        Set<Long> ids = new HashSet<>();
        for (User u : userRepository.findByCenterId(centerId)) {
            if (u.getRole() == Role.BRANCH_ADMIN && Boolean.TRUE.equals(u.getIsActive()) && u.getBranchId() != null) {
                ids.add(u.getBranchId());
            }
        }
        return ids;
    }

    private static boolean decidedByBranch(DeletionRequest r, Set<Long> managed) {
        return r.getBranchId() != null && managed.contains(r.getBranchId());
    }

    private List<DeletionRequest> reviewable(UserPrincipal reviewer, Set<Long> managed) {
        if (isBranchManager(reviewer)) {
            return requestRepository.findByCenterIdAndBranchIdOrderByCreatedAtDesc(
                    reviewer.getCenterId(), reviewer.getBranchId());
        }
        return requestRepository.findByCenterIdOrderByCreatedAtDesc(reviewer.getCenterId()).stream()
                .filter(r -> !decidedByBranch(r, managed)).toList();
    }

    private DeletionRequest pendingForReviewer(Long id, UserPrincipal reviewer) {
        requireReviewer(reviewer);
        DeletionRequest r = requestRepository.findById(id)
                .filter(x -> x.getCenterId().equals(reviewer.getCenterId()))
                .orElseThrow(() -> new ResourceNotFoundException("Deletion request", "id", id));
        boolean branchDecides = decidedByBranch(r, managedBranches(reviewer.getCenterId()));
        boolean allowed = isBranchManager(reviewer)
                ? reviewer.getBranchId().equals(r.getBranchId())
                : !branchDecides;
        if (!allowed) {
            throw new AccessDeniedException(branchDecides
                    ? "This request is decided by the branch manager of " + Optional.ofNullable(r.getBranchName()).orElse("that branch") + "."
                    : "This request is not for your branch.");
        }
        if (r.getStatus() != DeletionRequestStatus.PENDING) {
            throw new IllegalArgumentException("This request has already been " + r.getStatus().name().toLowerCase() + ".");
        }
        return r;
    }

    /** Branch a record belongs to (studies with no branch belong to the main branch). Null = center level. */
    private Long recordBranch(DeletionTarget type, Long id, Long centerId) {
        return switch (type) {
            case STUDY -> studyBranch(loadStudy(id, centerId));
            case REPORT -> studyBranch(loadReport(id, centerId).getStudy());
            case PATIENT -> {
                Set<Long> b = patientStudyBranches(id, centerId);
                yield b.size() == 1 ? b.iterator().next() : null;
            }
        };
    }

    private Set<Long> patientStudyBranches(Long patientId, Long centerId) {
        loadPatient(patientId, centerId);
        Set<Long> ids = new HashSet<>();
        for (Study s : studyRepository.findByPatientId(patientId)) {
            Long b = studyBranch(s);
            if (b != null) ids.add(b);
        }
        return ids;
    }

    private Long studyBranch(Study s) {
        if (s.getBranch() != null) return s.getBranch().getId();
        Long centerId = s.getCenter() != null ? s.getCenter().getId() : null;
        return centerId == null ? null
                : branchRepository.findFirstByCenterIdAndIsMainTrue(centerId).map(Branch::getId).orElse(null);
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

    private DeletionRequestResponse toResponse(DeletionRequest r, Set<Long> managed) {
        return DeletionRequestResponse.builder()
                .id(r.getId())
                .targetType(r.getTargetType())
                .targetId(r.getTargetId())
                .targetLabel(r.getTargetLabel())
                .reason(r.getReason())
                .status(r.getStatus())
                .requestedByName(r.getRequestedByName())
                .reviewNote(r.getReviewNote())
                .reviewedByName(r.getReviewedByName())
                .branchName(r.getBranchName())
                .decidedBy(decidedByBranch(r, managed) ? "BRANCH_MANAGER" : "CENTER_ADMIN")
                .createdAt(r.getCreatedAt())
                .reviewedAt(r.getReviewedAt())
                .build();
    }
}
