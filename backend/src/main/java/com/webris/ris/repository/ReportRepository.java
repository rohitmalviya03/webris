package com.webris.ris.repository;

import com.webris.ris.entity.Report;
import com.webris.ris.enums.ReportStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReportRepository extends JpaRepository<Report, Long> {
    Optional<Report> findByStudyId(Long studyId);

    @Query("SELECT r FROM Report r JOIN FETCH r.study s JOIN FETCH s.patient JOIN FETCH r.doctor " +
           "LEFT JOIN FETCH r.approvedBy WHERE r.doctor.id = :doctorId")
    List<Report> findByDoctorId(@Param("doctorId") Long doctorId);

    List<Report> findByDoctorIdAndStatus(Long doctorId, ReportStatus status);

    /** Final reports of a doctor in a time range (by the time they were finalised). */
    @Query("SELECT r FROM Report r JOIN FETCH r.study s JOIN FETCH s.patient WHERE r.doctor.id = :doctorId " +
           "AND r.status = :status AND r.approvedAt >= :from AND r.approvedAt < :to ORDER BY r.approvedAt DESC")
    List<Report> findFinalBetween(@Param("doctorId") Long doctorId, @Param("status") ReportStatus status,
                                  @Param("from") java.time.LocalDateTime from, @Param("to") java.time.LocalDateTime to);

    long countByDoctorIdAndStatus(Long doctorId, ReportStatus status);

    @Query("SELECT r FROM Report r JOIN FETCH r.study s JOIN FETCH s.patient JOIN FETCH r.doctor " +
           "LEFT JOIN FETCH r.approvedBy WHERE s.center.id = :centerId AND r.status = :status")
    List<Report> findByStudyCenterIdAndStatus(@Param("centerId") Long centerId,
                                              @Param("status") ReportStatus status);

    long countByStudyCenterIdAndStatus(Long centerId, ReportStatus status);
    long countByStudyCenterIdAndStatusIn(Long centerId, List<ReportStatus> statuses);

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(r) FROM Report r JOIN r.study s LEFT JOIN s.branch br WHERE s.center.id = :centerId AND (br.id = :branchId OR (:inclMain = true AND br IS NULL)) AND r.status IN :statuses")
    long countScopedByStatusIn(@org.springframework.data.repository.query.Param("centerId") Long centerId, @org.springframework.data.repository.query.Param("branchId") Long branchId, @org.springframework.data.repository.query.Param("inclMain") boolean inclMain,
                               @org.springframework.data.repository.query.Param("statuses") List<ReportStatus> statuses);
}
