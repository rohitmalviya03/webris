package com.webris.ris.controller;

import com.webris.ris.dto.request.ReportRequest;
import com.webris.ris.dto.response.ReportResponse;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.PdfReportService;
import com.webris.ris.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;
    private final com.webris.ris.service.BranchService branchService;
    private final PdfReportService pdfReportService;

    @PostMapping("/study/{studyId}")
    @PreAuthorize("hasRole('RADIOLOGIST')")
    public ResponseEntity<ReportResponse> saveReport(
            @PathVariable Long studyId,
            @RequestBody ReportRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.saveReport(
                studyId, request, currentUser));
    }

    @GetMapping("/study/{studyId}")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'REPORT_APPROVER', 'RADIOLOGIST')")
    public ResponseEntity<ReportResponse> getReportByStudy(
            @PathVariable Long studyId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.getReportByStudy(studyId, currentUser));
    }

    @GetMapping("/my-reports")
    @PreAuthorize("hasRole('RADIOLOGIST')")
    public ResponseEntity<List<ReportResponse>> getMyReports(
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.getReportsByDoctor(currentUser.getId()));
    }

    @GetMapping("/pending-approvals")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'REPORT_APPROVER')")
    public ResponseEntity<List<ReportResponse>> getPendingApprovals(
            @RequestParam(required = false) Long branchId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.getPendingApprovals(currentUser.getCenterId(),
                branchService.scope(currentUser, branchId)));
    }

    @GetMapping("/approved")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'REPORT_APPROVER')")
    public ResponseEntity<List<ReportResponse>> getApprovedReports(
            @RequestParam(required = false) Long branchId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.getApprovedReports(currentUser.getCenterId(),
                branchService.scope(currentUser, branchId)));
    }

    @PostMapping("/{reportId}/request-modification")
    @PreAuthorize("hasRole('RADIOLOGIST')")
    public ResponseEntity<ReportResponse> requestModification(
            @PathVariable Long reportId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.requestModification(reportId, currentUser));
    }

    @PostMapping("/{reportId}/approve")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'REPORT_APPROVER')")
    public ResponseEntity<ReportResponse> approveReport(
            @PathVariable Long reportId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.approveReport(reportId, currentUser));
    }

    @PostMapping("/{reportId}/reject")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'REPORT_APPROVER')")
    public ResponseEntity<ReportResponse> rejectReport(
            @PathVariable Long reportId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.rejectReport(reportId, body.get("reason"), currentUser));
    }

    @GetMapping("/{reportId}/pdf")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'REPORT_APPROVER', 'RADIOLOGIST')")
    public ResponseEntity<byte[]> downloadPdf(
            @PathVariable Long reportId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        byte[] pdf = pdfReportService.generateReportPdf(reportId, currentUser);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=report_" + reportId + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
