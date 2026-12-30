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

    /** Centers included in the plan + purchased extra centers. */
    public static int allowedBranches(Center c) {
        return com.webris.ris.config.PlanCatalog.of(c.getPlan()).maxCenters() + c.extraBranchCount();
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
}
