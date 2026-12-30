package com.webris.ris.service;

import com.webris.ris.dto.request.ReportRequest;
import com.webris.ris.dto.response.ReportResponse;
import com.webris.ris.entity.*;
import com.webris.ris.enums.ReportStatus;
import com.webris.ris.enums.StudyStatus;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.*;
import com.webris.ris.security.StudyAccessGuard;
import com.webris.ris.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepository;
    private final StudyRepository studyRepository;
    private final DoctorRepository doctorRepository;
    private final UserRepository userRepository;
    private final StudyAccessGuard accessGuard;

    @Transactional
    public ReportResponse saveReport(Long studyId, ReportRequest request, UserPrincipal caller) {
        Study study = studyRepository.findById(studyId)
                .orElseThrow(() -> new ResourceNotFoundException("Study", "id", studyId));
        accessGuard.check(study, caller);
        Doctor doctor = doctorRepository.findByUserId(caller.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor", "userId", caller.getId()));

        Report report = reportRepository.findByStudyId(studyId).orElse(
                Report.builder().study(study).doctor(doctor).build()
        );
        if (report.getId() != null && report.getStatus() == ReportStatus.APPROVED) {
            throw new IllegalArgumentException("This report is final. Choose Modify to reopen it first.");
        }

        report.setClinicalHistory(request.getClinicalHistory());
        report.setFindings(request.getFindings());
        report.setImpression(request.getImpression());
        report.setConclusion(request.getConclusion());
        report.setRecommendations(request.getRecommendations());

        if (request.isSubmit()) {
            report.setSubmittedAt(LocalDateTime.now());
            // No approval step: a submitted report is final and ready to print
            report.setStatus(ReportStatus.APPROVED);
            report.setApprovedAt(LocalDateTime.now());
            report.setRejectionReason(null);
            study.setStatus(StudyStatus.APPROVED);
        } else {
            report.setStatus(ReportStatus.DRAFT);
            study.setStatus(StudyStatus.REPORT_PENDING);
        }

        studyRepository.save(study);
        return toResponse(reportRepository.save(report));
    }

    @Transactional
    public ReportResponse approveReport(Long reportId, UserPrincipal caller) {
        if (true) throw new IllegalArgumentException("Report approval has been removed: submitted reports are final.");
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report", "id", reportId));
        accessGuard.check(report.getStudy(), caller);
        User approver = userRepository.findById(caller.getId()).orElse(null);

        report.setStatus(ReportStatus.APPROVED);
        report.setApprovedBy(approver);
        report.setApprovedAt(LocalDateTime.now());

        report.getStudy().setStatus(StudyStatus.APPROVED);
        studyRepository.save(report.getStudy());
        return toResponse(reportRepository.save(report));
    }

    @Transactional
    public ReportResponse rejectReport(Long reportId, String reason, UserPrincipal caller) {
        if (true) throw new IllegalArgumentException("Report approval has been removed: submitted reports are final.");
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report", "id", reportId));
        accessGuard.check(report.getStudy(), caller);

        report.setStatus(ReportStatus.REJECTED);
        report.setRejectionReason(reason);
        report.getStudy().setStatus(StudyStatus.REPORT_PENDING);
        studyRepository.save(report.getStudy());
        return toResponse(reportRepository.save(report));
    }

    @Transactional
    public ReportResponse requestModification(Long reportId, UserPrincipal caller) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report", "id", reportId));
        accessGuard.check(report.getStudy(), caller);

        report.setStatus(ReportStatus.DRAFT);
        report.setApprovedBy(null);
        report.setApprovedAt(null);
        report.setRejectionReason(null);
        report.getStudy().setStatus(StudyStatus.REPORT_PENDING);
        studyRepository.save(report.getStudy());
        return toResponse(reportRepository.save(report));
    }

    public ReportResponse getReportByStudy(Long studyId, UserPrincipal caller) {
        Report report = reportRepository.findByStudyId(studyId)
                .orElseThrow(() -> new ResourceNotFoundException("Report", "studyId", studyId));
        accessGuard.check(report.getStudy(), caller);
        return toResponse(report);
    }

    public List<ReportResponse> getReportsByDoctor(Long doctorUserId) {
        Doctor doctor = doctorRepository.findByUserId(doctorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor", "userId", doctorUserId));
        return reportRepository.findByDoctorId(doctor.getId()).stream().map(this::toResponse).toList();
    }

    public List<ReportResponse> getPendingApprovals(Long centerId, BranchService.Scope scope) {
        return reportRepository.findByStudyCenterIdAndStatus(centerId, ReportStatus.SUBMITTED)
                .stream().filter(r -> BranchService.inScope(scope, r.getStudy().getBranch()))
                .map(this::toResponse).toList();
    }

    public List<ReportResponse> getApprovedReports(Long centerId, BranchService.Scope scope) {
        return reportRepository.findByStudyCenterIdAndStatus(centerId, ReportStatus.APPROVED)
                .stream().filter(r -> BranchService.inScope(scope, r.getStudy().getBranch()))
                .map(this::toResponse).toList();
    }

    public List<ReportResponse> getPendingApprovals(Long centerId) {
        return reportRepository.findByStudyCenterIdAndStatus(centerId, ReportStatus.SUBMITTED)
                .stream().map(this::toResponse).toList();
    }

    public List<ReportResponse> getApprovedReports(Long centerId) {
        return reportRepository.findByStudyCenterIdAndStatus(centerId, ReportStatus.APPROVED)
                .stream().map(this::toResponse).toList();
    }

    public ReportResponse toResponse(Report r) {
        return ReportResponse.builder()
                .id(r.getId())
                .studyId(r.getStudy().getId())
                .labNo(r.getStudy().getLabNo())
                .patientName(r.getStudy().getPatient().getFullName())
                .studyDescription(r.getStudy().getStudyDescription())
                .branchId(r.getStudy().getBranch() != null ? r.getStudy().getBranch().getId() : null)
                .doctorUserId(r.getDoctor().getUser() != null ? r.getDoctor().getUser().getId() : null)
                .doctorHasSignature(r.getDoctor().getSignatureVersion() != null)
                .branchName(r.getStudy().getBranch() != null ? r.getStudy().getBranch().getName() : null)
                .branchAddress(r.getStudy().getBranch() != null ? r.getStudy().getBranch().getAddress() : null)
                .branchPhone(r.getStudy().getBranch() != null ? r.getStudy().getBranch().getPhone() : null)
                .branchMain(r.getStudy().getBranch() != null ? r.getStudy().getBranch().getIsMain() : null)
                .doctorId(r.getDoctor().getId())
                .doctorName(r.getDoctor().getName())
                .doctorQualification(r.getDoctor().getQualification())
                .clinicalHistory(r.getClinicalHistory())
                .findings(r.getFindings())
                .impression(r.getImpression())
                .conclusion(r.getConclusion())
                .recommendations(r.getRecommendations())
                .status(r.getStatus())
                .submittedAt(r.getSubmittedAt())
                .approvedByName(r.getApprovedBy() != null ? r.getApprovedBy().getFullName() : null)
                .approvedAt(r.getApprovedAt())
                .rejectionReason(r.getRejectionReason())
                .pdfUrl(r.getPdfUrl())
                .createdAt(r.getCreatedAt())
                .updatedAt(r.getUpdatedAt())
                .build();
    }
}
