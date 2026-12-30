package com.webris.ris.service;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.pdf.draw.LineSeparator;
import com.webris.ris.entity.Report;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.ReportRepository;
import com.webris.ris.security.StudyAccessGuard;
import com.webris.ris.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
public class PdfReportService {

    private final ReportRepository reportRepository;
    private final StudyAccessGuard accessGuard;
    private final ReportHeaderService headerService;
    private final SignatureService signatureService;

    public byte[] generateReportPdf(Long reportId, UserPrincipal caller) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report", "id", reportId));
        accessGuard.check(report.getStudy(), caller);

        com.webris.ris.dto.response.ReportHeaderDto header =
                headerService.forBranch(report.getStudy().getCenter(), report.getStudy().getBranch());
        boolean preprinted = "PREPRINTED".equals(header.getLetterheadMode());
        float mm = 72f / 25.4f;
        float top = preprinted ? header.getHeaderSpaceMm() * mm : 40;
        float bottom = preprinted ? Math.max(40, header.getFooterSpaceMm() * mm) : 40;

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 50, 50, top, bottom);
            PdfWriter.getInstance(document, baos);
            document.open();

            Font titleFont = new Font(Font.HELVETICA, 18, Font.BOLD, Color.DARK_GRAY);
            Font headerFont = new Font(Font.HELVETICA, 11, Font.BOLD);
            Font labelFont = new Font(Font.HELVETICA, 10, Font.BOLD);
            Font valueFont = new Font(Font.HELVETICA, 10, Font.NORMAL);
            Font sectionFont = new Font(Font.HELVETICA, 12, Font.BOLD, new Color(0, 102, 204));

            // Header: the branch's letterhead, unless the paper already has one printed on it
            if (!preprinted) addLetterhead(document, header, titleFont);

            document.add(new Paragraph(" "));
            addLineSeparator(document);
            document.add(new Paragraph(" "));

            // Title
            Paragraph title = new Paragraph("RADIOLOGY REPORT", headerFont);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            document.add(new Paragraph(" "));

            // Patient details table
            PdfPTable patientTable = new PdfPTable(4);
            patientTable.setWidthPercentage(100);
            addCell(patientTable, "Patient Name:", labelFont, true);
            addCell(patientTable, report.getStudy().getPatient().getFullName(), valueFont, false);
            addCell(patientTable, "Patient ID:", labelFont, true);
            addCell(patientTable, report.getStudy().getPatient().getPatientCode(), valueFont, false);

            addCell(patientTable, "Age/Gender:", labelFont, true);
            String ageGender = (report.getStudy().getPatient().getAge() != null ?
                    report.getStudy().getPatient().getAge() + " Yrs" : "") +
                    (report.getStudy().getPatient().getGender() != null ?
                    " / " + report.getStudy().getPatient().getGender() : "");
            addCell(patientTable, ageGender, valueFont, false);
            addCell(patientTable, "Ref. Doctor:", labelFont, true);
            addCell(patientTable, nvl(report.getStudy().getReferringDoctor()), valueFont, false);

            addCell(patientTable, "Lab No:", labelFont, true);
            addCell(patientTable, report.getStudy().getLabNo(), valueFont, false);
            addCell(patientTable, "Study:", labelFont, true);
            addCell(patientTable, report.getStudy().getStudyDescription(), valueFont, false);

            addCell(patientTable, "Modality:", labelFont, true);
            addCell(patientTable, report.getStudy().getModality().name(), valueFont, false);
            addCell(patientTable, "Report Date:", labelFont, true);
            String reportDate = report.getApprovedAt() != null ?
                    report.getApprovedAt().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm")) :
                    report.getCreatedAt().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm"));
            addCell(patientTable, reportDate, valueFont, false);

            document.add(patientTable);
            document.add(new Paragraph(" "));
            addLineSeparator(document);
            document.add(new Paragraph(" "));

            // Clinical history
            if (report.getClinicalHistory() != null && !report.getClinicalHistory().isBlank()) {
                document.add(new Paragraph("CLINICAL HISTORY", sectionFont));
                document.add(new Paragraph(report.getClinicalHistory(), valueFont));
                document.add(new Paragraph(" "));
            }

            // Findings
            if (report.getFindings() != null && !report.getFindings().isBlank()) {
                document.add(new Paragraph("FINDINGS", sectionFont));
                document.add(new Paragraph(report.getFindings(), valueFont));
                document.add(new Paragraph(" "));
            }

            // Impression
            if (report.getImpression() != null && !report.getImpression().isBlank()) {
                document.add(new Paragraph("IMPRESSION", sectionFont));
                document.add(new Paragraph(report.getImpression(), valueFont));
                document.add(new Paragraph(" "));
            }

            // Conclusion
            if (report.getConclusion() != null && !report.getConclusion().isBlank()) {
                document.add(new Paragraph("CONCLUSION", sectionFont));
                document.add(new Paragraph(report.getConclusion(), valueFont));
                document.add(new Paragraph(" "));
            }

            // Recommendations
            if (report.getRecommendations() != null && !report.getRecommendations().isBlank()) {
                document.add(new Paragraph("RECOMMENDATIONS", sectionFont));
                document.add(new Paragraph(report.getRecommendations(), valueFont));
                document.add(new Paragraph(" "));
            }

            addLineSeparator(document);
            document.add(new Paragraph(" "));

            // Signature
            PdfPTable sigTable = new PdfPTable(2);
            sigTable.setWidthPercentage(100);
            PdfPCell sigCell = new PdfPCell();
            sigCell.setBorder(Rectangle.NO_BORDER);
            sigCell.addElement(new Paragraph(" "));
            sigTable.addCell(sigCell);

            PdfPCell drCell = new PdfPCell();
            drCell.setBorder(Rectangle.NO_BORDER);
            drCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            // Signature image only on a final report
            if (report.getStatus() == com.webris.ris.enums.ReportStatus.APPROVED) {
                try {
                    var sig = signatureService.forDoctor(report.getDoctor()).map(com.webris.ris.entity.DoctorSignature::getData).orElse(null);
                    if (sig != null) {
                        com.lowagie.text.Image img = com.lowagie.text.Image.getInstance(sig);
                        img.scaleToFit(130, 45);
                        img.setAlignment(Element.ALIGN_RIGHT);
                        drCell.addElement(img);
                    }
                } catch (Exception ignored) {
                    // an unreadable image should never stop the report
                }
            }
            drCell.addElement(new Paragraph(report.getDoctor().getName(), labelFont));
            drCell.addElement(new Paragraph(nvl(report.getDoctor().getQualification()), valueFont));
            drCell.addElement(new Paragraph("Radiologist", valueFont));
            if (report.getStatus() == com.webris.ris.enums.ReportStatus.APPROVED && report.getApprovedAt() != null) {
                drCell.addElement(new Paragraph("Electronically signed on "
                        + report.getApprovedAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a")),
                        new Font(Font.HELVETICA, 8, Font.ITALIC, Color.GRAY)));
            }
            sigTable.addCell(drCell);
            document.add(sigTable);

            if (header.getFooter() != null) {
                document.add(new Paragraph(" "));
                Paragraph foot = new Paragraph(header.getFooter(), new Font(Font.HELVETICA, 8, Font.NORMAL, Color.GRAY));
                foot.setAlignment(Element.ALIGN_CENTER);
                document.add(foot);
            }

            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate PDF: " + e.getMessage(), e);
        }
    }

    /** Logo on the left, name and contact lines beside it. */
    private void addLetterhead(Document document, com.webris.ris.dto.response.ReportHeaderDto h, Font titleFont)
            throws DocumentException {
        String title = h.getTitle() != null ? h.getTitle() : h.getCenterName();
        Font small = new Font(Font.HELVETICA, 9, Font.NORMAL, Color.DARK_GRAY);
        Font tag = new Font(Font.HELVETICA, 10, Font.ITALIC, Color.GRAY);

        PdfPTable t;
        com.lowagie.text.Image logo = null;
        try {
            var bytes = headerService.logo(h.getBranchId()).map(com.webris.ris.entity.BranchLogo::getData).orElse(null);
            if (bytes != null) {
                logo = com.lowagie.text.Image.getInstance(bytes);
                logo.scaleToFit(80, 60);
            }
        } catch (Exception ignored) {
            logo = null; // an unreadable logo should never stop the report
        }
        if (logo != null) {
            t = new PdfPTable(new float[]{1.1f, 5f});
            PdfPCell lc = new PdfPCell(logo, false);
            lc.setBorder(Rectangle.NO_BORDER);
            lc.setVerticalAlignment(Element.ALIGN_MIDDLE);
            t.addCell(lc);
        } else {
            t = new PdfPTable(1);
        }
        t.setWidthPercentage(100);
        PdfPCell tc = new PdfPCell();
        tc.setBorder(Rectangle.NO_BORDER);
        tc.setVerticalAlignment(Element.ALIGN_MIDDLE);
        tc.addElement(new Paragraph(title, titleFont));
        if (h.getTagline() != null) tc.addElement(new Paragraph(h.getTagline(), tag));
        if (!h.isMainBranch() && h.getBranchName() != null) tc.addElement(new Paragraph(h.getBranchName(), small));
        if (h.getAddress() != null) tc.addElement(new Paragraph(h.getAddress(), small));
        String contact = String.join("   ", java.util.stream.Stream.of(
                h.getPhone() != null ? "Ph: " + h.getPhone() : null, h.getEmail(), h.getWebsite())
                .filter(java.util.Objects::nonNull).toList());
        if (!contact.isBlank()) tc.addElement(new Paragraph(contact, small));
        if (h.getRegistration() != null) tc.addElement(new Paragraph(h.getRegistration(), small));
        t.addCell(tc);
        document.add(t);
    }

    private void addLineSeparator(Document document) throws DocumentException {
        LineSeparator ls = new LineSeparator();
        ls.setLineColor(new Color(200, 200, 200));
        document.add(new Chunk(ls));
    }

    private void addCell(PdfPTable table, String text, Font font, boolean isLabel) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(4);
        if (isLabel) {
            cell.setBackgroundColor(new Color(245, 245, 245));
        }
        table.addCell(cell);
    }

    private String nvl(String val) {
        return val != null ? val : "";
    }
}
