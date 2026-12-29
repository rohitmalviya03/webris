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
    private final PdfReportService pdfReportService;

    @PostMapping("/study/{studyId}")
    @PreAuthorize("hasRole('RADIOLOGIST')")
    public ResponseEntity<ReportResponse> saveReport(
            @PathVariable Long studyId,
            @RequestBody ReportRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.saveReport(
                studyId, request, currentUser.getId(), currentUser.getCenterId()));
    }

    @GetMapping("/study/{studyId}")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'REPORT_APPROVER', 'RADIOLOGIST')")
    public ResponseEntity<ReportResponse> getReportByStudy(
            @PathVariable Long studyId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.getReportByStudy(studyId, currentUser.getCenterId()));
    }

    @GetMapping("/my-reports")
    public ResponseEntity<List<ReportResponse>> getMyReports(
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.getReportsByDoctor(currentUser.getId()));
    }

    @GetMapping("/pending-approvals")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'REPORT_APPROVER')")
    public ResponseEntity<List<ReportResponse>> getPendingApprovals(
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.getPendingApprovals(currentUser.getCenterId()));
    }

    @GetMapping("/approved")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'REPORT_APPROVER')")
    public ResponseEntity<List<ReportResponse>> getApprovedReports(
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.getApprovedReports(currentUser.getCenterId()));
    }

    @PostMapping("/{reportId}/request-modification")
    @PreAuthorize("hasRole('RADIOLOGIST')")
    public ResponseEntity<ReportResponse> requestModification(
            @PathVariable Long reportId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.requestModification(reportId, currentUser.getCenterId()));
    }

    @PostMapping("/{reportId}/approve")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'REPORT_APPROVER')")
    public ResponseEntity<ReportResponse> approveReport(
            @PathVariable Long reportId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.approveReport(
                reportId, currentUser.getId(), currentUser.getCenterId()));
    }

    @PostMapping("/{reportId}/reject")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'REPORT_APPROVER')")
    public ResponseEntity<ReportResponse> rejectReport(
            @PathVariable Long reportId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(reportService.rejectReport(
                reportId, body.get("reason"), currentUser.getId(), currentUser.getCenterId()));
    }

    @GetMapping("/{reportId}/pdf")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'REPORT_APPROVER', 'RADIOLOGIST')")
    public ResponseEntity<byte[]> downloadPdf(
            @PathVariable Long reportId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        byte[] pdf = pdfReportService.generateReportPdf(reportId, currentUser.getCenterId());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=report_" + reportId + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
