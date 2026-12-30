package com.webris.ris.repository;

import com.webris.ris.entity.Study;
import com.webris.ris.enums.StudyStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface StudyRepository extends JpaRepository<Study, Long> {
    Optional<Study> findByLabNo(String labNo);
    Optional<Study> findByAccessionNumber(String accessionNumber);
    Optional<Study> findByOrthancStudyId(String orthancStudyId);

    Page<Study> findByCenterId(Long centerId, Pageable pageable);
    Page<Study> findByCenterIdAndStatus(Long centerId, StudyStatus status, Pageable pageable);

    List<Study> findByAssignedDoctorIdAndStatusIn(Long doctorId, List<StudyStatus> statuses);

    @Query("SELECT s FROM Study s WHERE s.center.id = :centerId AND " +
           "s.createdAt BETWEEN :start AND :end")
    List<Study> findByCenterAndDateRange(@Param("centerId") Long centerId,
                                          @Param("start") LocalDateTime start,
                                          @Param("end") LocalDateTime end);

    long countByCenterId(Long centerId);
    long countByAssignedDoctorIdAndAssignedAtBetween(Long doctorId, LocalDateTime start, LocalDateTime end);

    // ── Branch-scoped counts (studies with no branch belong to the main branch) ──
    @Query("SELECT COUNT(s) FROM Study s LEFT JOIN s.branch br WHERE s.center.id = :centerId AND (br.id = :branchId OR (:inclMain = true AND br IS NULL))")
    long countScoped(@Param("centerId") Long centerId, @Param("branchId") Long branchId, @Param("inclMain") boolean inclMain);

    @Query("SELECT COUNT(s) FROM Study s LEFT JOIN s.branch br WHERE s.center.id = :centerId AND (br.id = :branchId OR (:inclMain = true AND br IS NULL)) AND s.status IN :statuses")
    long countScopedByStatusIn(@Param("centerId") Long centerId, @Param("branchId") Long branchId, @Param("inclMain") boolean inclMain, @Param("statuses") List<StudyStatus> statuses);

    @Query("SELECT COUNT(s) FROM Study s LEFT JOIN s.branch br WHERE s.center.id = :centerId AND (br.id = :branchId OR (:inclMain = true AND br IS NULL)) AND s.createdAt >= :start AND s.createdAt < :end")
    long countScopedCreatedBetween(@Param("centerId") Long centerId, @Param("branchId") Long branchId, @Param("inclMain") boolean inclMain, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT COUNT(DISTINCT s.patient.id) FROM Study s LEFT JOIN s.branch br WHERE s.center.id = :centerId AND (br.id = :branchId OR (:inclMain = true AND br IS NULL))")
    long countScopedPatients(@Param("centerId") Long centerId, @Param("branchId") Long branchId, @Param("inclMain") boolean inclMain);
    long countByCenterIdAndStatus(Long centerId, StudyStatus status);
    long countByCenterIdAndStatusIn(Long centerId, List<StudyStatus> statuses);
    long countByCenterIdAndCreatedAtBetween(Long centerId, LocalDateTime start, LocalDateTime end);
    long countByCreatedAtBetween(LocalDateTime start, LocalDateTime end);
    long countByAssignedDoctorIdAndStatusIn(Long doctorId, List<StudyStatus> statuses);

    @Query("SELECT COUNT(s) FROM Study s WHERE s.center.id = :centerId AND " +
           "s.createdAt >= :startOfDay AND s.createdAt < :endOfDay")
    long countTodaysStudies(@Param("centerId") Long centerId,
                             @Param("startOfDay") LocalDateTime startOfDay,
                             @Param("endOfDay") LocalDateTime endOfDay);

    @Query("SELECT s.center.id, COUNT(s) FROM Study s WHERE s.center.id IN :centerIds GROUP BY s.center.id")
    List<Object[]> countGroupedByCenterIds(@Param("centerIds") List<Long> centerIds);

    @Query("SELECT s.center.id, COUNT(s) FROM Study s WHERE s.center.id IN :centerIds " +
           "AND s.createdAt BETWEEN :start AND :end GROUP BY s.center.id")
    List<Object[]> countMonthlyGroupedByCenterIds(@Param("centerIds") List<Long> centerIds,
                                                   @Param("start") LocalDateTime start,
                                                   @Param("end") LocalDateTime end);

    List<Study> findByPatientId(Long patientId);
    long countByBranchId(Long branchId);

    long countByCenterIdAndBranchIsNull(Long centerId);

    List<Study> findTop200ByCenterIdAndOrthancStudyIdIsNotNullAndImagesPurgedAtIsNullAndCreatedAtBefore(
            Long centerId, LocalDateTime before);

    @Query(value = "SELECT s FROM Study s LEFT JOIN s.branch b WHERE s.center.id = :centerId " +
                   "AND (b.id = :branchId OR (:includeUnassigned = true AND b IS NULL)) " +
                   "AND (:status IS NULL OR s.status = :status)",
           countQuery = "SELECT COUNT(s) FROM Study s LEFT JOIN s.branch b WHERE s.center.id = :centerId " +
                   "AND (b.id = :branchId OR (:includeUnassigned = true AND b IS NULL)) " +
                   "AND (:status IS NULL OR s.status = :status)")
    Page<Study> findByCenterAndBranch(@Param("centerId") Long centerId, @Param("branchId") Long branchId,
                                      @Param("includeUnassigned") boolean includeUnassigned,
                                      @Param("status") StudyStatus status, Pageable pageable);

    /** [branchId (null = main/unassigned), studies] for a date range */
    @Query("SELECT br.id, COUNT(s) FROM Study s LEFT JOIN s.branch br WHERE s.center.id = :centerId " +
           "AND s.createdAt BETWEEN :from AND :to GROUP BY br.id")
    List<Object[]> countByBranch(@Param("centerId") Long centerId,
                                 @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
