package com.webris.ris.repository;

import com.webris.ris.entity.DeletionRequest;
import com.webris.ris.enums.DeletionRequestStatus;
import com.webris.ris.enums.DeletionTarget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DeletionRequestRepository extends JpaRepository<DeletionRequest, Long> {

    List<DeletionRequest> findByCenterIdOrderByCreatedAtDesc(Long centerId);

    List<DeletionRequest> findByCenterIdAndStatusOrderByCreatedAtDesc(Long centerId, DeletionRequestStatus status);

    List<DeletionRequest> findByRequestedByIdOrderByCreatedAtDesc(Long userId);

    boolean existsByTargetTypeAndTargetIdAndStatus(DeletionTarget type, Long targetId, DeletionRequestStatus status);

    List<DeletionRequest> findByTargetTypeAndTargetIdAndStatus(DeletionTarget type, Long targetId, DeletionRequestStatus status);

    List<DeletionRequest> findByCenterIdAndBranchIdOrderByCreatedAtDesc(Long centerId, Long branchId);

    long countByCenterIdAndStatus(Long centerId, DeletionRequestStatus status);
}
