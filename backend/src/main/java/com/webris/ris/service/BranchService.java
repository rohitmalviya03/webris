package com.webris.ris.service;

import com.webris.ris.dto.request.BranchRequest;
import com.webris.ris.dto.response.BranchResponse;
import com.webris.ris.entity.Branch;
import com.webris.ris.entity.Center;
import com.webris.ris.exception.PlanRestrictionException;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.BranchRepository;
import com.webris.ris.repository.CenterRepository;
import com.webris.ris.repository.StudyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Branches (locations) of a center. One main branch is included; each extra one is a paid add-on. */
@Service
@RequiredArgsConstructor
public class BranchService {

    private final BranchRepository branchRepository;
    private final CenterRepository centerRepository;
    private final StudyRepository studyRepository;
    private final com.webris.ris.repository.BillingRepository billingRepository;
    private final com.webris.ris.repository.BranchTestPriceRepository testPriceRepository;
    private final com.webris.ris.repository.TestCatalogRepository testCatalogRepository;

    /** Centers included in the plan + purchased extra centers. */
    public static int allowedBranches(Center c) {
        return c.planCenters() + c.extraBranchCount();
    }

    /** The center's main branch, created on first use. */
    @Transactional
    public Branch mainBranch(Center c) {
        return branchRepository.findFirstByCenterIdAndIsMainTrue(c.getId())
                .orElseGet(() -> branchRepository.save(Branch.builder()
                        .centerId(c.getId())
                        .name(c.getName())
                        .address(c.getAddress())
                        .phone(c.getPhone())
                        .isMain(true)
                        .isActive(true)
                        .build()));
    }

    @Transactional
    public List<BranchResponse> list(Long centerId) {
        Center c = center(centerId);
        mainBranch(c);
        return branchRepository.findByCenterIdOrderByIsMainDescNameAsc(centerId).stream()
                .map(b -> toResponse(b, studyRepository.countByBranchId(b.getId())
                        + (Boolean.TRUE.equals(b.getIsMain()) ? studyRepository.countByCenterIdAndBranchIsNull(centerId) : 0)))
                .toList();
    }

    @Transactional
    public long activeCount(Long centerId) {
        Center c = center(centerId);
        mainBranch(c);
        return branchRepository.countByCenterIdAndIsActiveTrue(centerId);
    }

    @Transactional
    public BranchResponse create(Long centerId, BranchRequest req) {
        Center c = center(centerId);
        mainBranch(c);
        checkRoom(c);
        Branch b = branchRepository.save(Branch.builder()
                .centerId(centerId)
                .name(req.getName().trim())
                .address(req.getAddress())
                .phone(req.getPhone())
                .isMain(false)
                .isActive(true)
                .build());
        return toResponse(b, 0);
    }

    @Transactional
    public BranchResponse update(Long centerId, Long id, BranchRequest req) {
        Branch b = branch(centerId, id);
        b.setName(req.getName().trim());
        b.setAddress(req.getAddress());
        b.setPhone(req.getPhone());
        return toResponse(branchRepository.save(b), studyRepository.countByBranchId(b.getId()));
    }

    @Transactional
    public BranchResponse toggle(Long centerId, Long id) {
        Branch b = branch(centerId, id);
        if (Boolean.TRUE.equals(b.getIsMain())) {
            throw new IllegalArgumentException("The main branch cannot be turned off.");
        }
        if (!Boolean.TRUE.equals(b.getIsActive())) {
            checkRoom(center(centerId));
        }
        b.setIsActive(!Boolean.TRUE.equals(b.getIsActive()));
        return toResponse(branchRepository.save(b), studyRepository.countByBranchId(b.getId()));
    }

    /**
     * Which branch a list should show. Branch-bound users (receptionist, technician, branch manager)
     * always see their own branch; others see the requested branch, or all branches when null.
     * Returns null for "all branches".
     */
    public record Scope(Long branchId, boolean includeUnassigned) {}

    @Transactional(readOnly = true)
    public Scope scope(com.webris.ris.security.UserPrincipal caller, Long requestedBranchId) {
        boolean reportingTeam = com.webris.ris.enums.Role.RADIOLOGIST.name().equals(caller.getRole())
                || com.webris.ris.enums.Role.REPORT_APPROVER.name().equals(caller.getRole());
        Long id = (!reportingTeam && caller.getBranchId() != null) ? caller.getBranchId() : requestedBranchId;
        if (id == null) return null;
        Branch b = branch(caller.getCenterId(), id);
        // studies created before branches existed belong to the main branch
        return new Scope(b.getId(), Boolean.TRUE.equals(b.getIsMain()));
    }

    public static boolean inScope(Scope scope, Branch studyBranch) {
        if (scope == null) return true;
        if (studyBranch == null) return scope.includeUnassigned();
        return scope.branchId().equals(studyBranch.getId());
    }

    /** Branch for a new study: the chosen active branch of this center, or the main branch. */
    @Transactional
    public Branch branchForStudy(Center c, Long branchId) {
        if (branchId == null) return mainBranch(c);
        Branch b = branch(c.getId(), branchId);
        if (!Boolean.TRUE.equals(b.getIsActive())) {
            throw new IllegalArgumentException("Branch '" + b.getName() + "' is turned off.");
        }
        return b;
    }

    private void checkRoom(Center c) {
        int allowed = allowedBranches(c);
        if (branchRepository.countByCenterIdAndIsActiveTrue(c.getId()) >= allowed) {
            throw new PlanRestrictionException("Your plan allows " + allowed + " center"
                    + (allowed == 1 ? "" : "s") + ". Add an extra center from My Plan to open another branch.");
        }
    }

    private Center center(Long centerId) {
        return centerRepository.findById(centerId)
                .orElseThrow(() -> new ResourceNotFoundException("Center", "id", centerId));
    }

    private Branch branch(Long centerId, Long id) {
        return branchRepository.findById(id)
                .filter(b -> b.getCenterId().equals(centerId))
                .orElseThrow(() -> new ResourceNotFoundException("Branch", "id", id));
    }

    private static BranchResponse toResponse(Branch b, long studies) {
        return BranchResponse.builder()
                .id(b.getId())
                .name(b.getName())
                .address(b.getAddress())
                .phone(b.getPhone())
                .main(Boolean.TRUE.equals(b.getIsMain()))
                .active(Boolean.TRUE.equals(b.getIsActive()))
                .studies(studies)
                .build();
    }

    // ── Collection report ────────────────────────────────────────────────────

    /** Studies and collection per branch between two dates (inclusive). Branch-bound users get their branch only. */
    @Transactional
    public java.util.List<com.webris.ris.dto.response.BranchReportRow> report(
            com.webris.ris.security.UserPrincipal caller, java.time.LocalDate from, java.time.LocalDate to) {
        Long centerId = caller.getCenterId();
        Center c = center(centerId);
        Branch main = mainBranch(c);
        java.time.LocalDateTime start = from.atStartOfDay();
        java.time.LocalDateTime end = to.atTime(23, 59, 59);

        java.util.Map<Long, com.webris.ris.dto.response.BranchReportRow> rows = new java.util.LinkedHashMap<>();
        for (Branch b : branchRepository.findByCenterIdOrderByIsMainDescNameAsc(centerId)) {
            rows.put(b.getId(), com.webris.ris.dto.response.BranchReportRow.builder()
                    .branchId(b.getId()).branchName(b.getName()).main(Boolean.TRUE.equals(b.getIsMain()))
                    .grossAmount(java.math.BigDecimal.ZERO).discount(java.math.BigDecimal.ZERO)
                    .collection(java.math.BigDecimal.ZERO).byPaymentMode(new java.util.TreeMap<>()).build());
        }
        for (Object[] r : studyRepository.countByBranch(centerId, start, end)) {
            Long id = r[0] != null ? (Long) r[0] : main.getId();
            var row = rows.get(id);
            if (row != null) row.setStudies(row.getStudies() + ((Number) r[1]).longValue());
        }
        for (Object[] r : billingRepository.collectionByBranch(centerId, start, end)) {
            Long id = r[0] != null ? (Long) r[0] : main.getId();
            var row = rows.get(id);
            if (row == null) continue;
            String mode = r[1] != null && !((String) r[1]).isBlank() ? (String) r[1] : "OTHER";
            java.math.BigDecimal net = (java.math.BigDecimal) r[5];
            row.setBills(row.getBills() + ((Number) r[2]).longValue());
            row.setGrossAmount(row.getGrossAmount().add((java.math.BigDecimal) r[3]));
            row.setDiscount(row.getDiscount().add((java.math.BigDecimal) r[4]));
            row.setCollection(row.getCollection().add(net));
            row.getByPaymentMode().merge(mode, net, java.math.BigDecimal::add);
        }
        Scope scope = scope(caller, null);
        return rows.values().stream()
                .filter(r -> scope == null || scope.branchId().equals(r.getBranchId()))
                .toList();
    }

    // ── Branch test prices ───────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public java.util.List<com.webris.ris.dto.response.BranchTestPriceItem> testPrices(Long centerId, Long branchId) {
        branch(centerId, branchId);
        java.util.Map<Long, java.math.BigDecimal> overrides = new java.util.HashMap<>();
        testPriceRepository.findByBranchId(branchId).forEach(p -> overrides.put(p.getTestId(), p.getPrice()));
        return testCatalogRepository.findByCenterIdAndIsActiveTrueOrderByTestNameAsc(centerId).stream()
                .map(t -> com.webris.ris.dto.response.BranchTestPriceItem.builder()
                        .testId(t.getId()).testName(t.getTestName()).modality(t.getModality())
                        .defaultPrice(t.getPrice()).branchPrice(overrides.get(t.getId())).build())
                .toList();
    }

    /** Set or clear (price = null) a branch's own price for each listed test. */
    @Transactional
    public java.util.List<com.webris.ris.dto.response.BranchTestPriceItem> saveTestPrices(
            Long centerId, Long branchId, java.util.List<com.webris.ris.dto.response.BranchTestPriceItem> items) {
        branch(centerId, branchId);
        for (var item : items) {
            if (item.getTestId() == null) continue;
            testCatalogRepository.findByIdAndCenterId(item.getTestId(), centerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Test", "id", item.getTestId()));
            var existing = testPriceRepository.findByBranchIdAndTestId(branchId, item.getTestId());
            if (item.getBranchPrice() == null) {
                existing.ifPresent(testPriceRepository::delete);
            } else {
                if (item.getBranchPrice().signum() < 0) throw new IllegalArgumentException("Price must be zero or more");
                var p = existing.orElseGet(() -> com.webris.ris.entity.BranchTestPrice.builder()
                        .branchId(branchId).testId(item.getTestId()).build());
                p.setPrice(item.getBranchPrice());
                testPriceRepository.save(p);
            }
        }
        return testPrices(centerId, branchId);
    }
}
