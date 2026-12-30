package com.webris.ris.service;

import com.webris.ris.dto.response.ReportHeaderDto;
import com.webris.ris.entity.Branch;
import com.webris.ris.entity.BranchLogo;
import com.webris.ris.entity.Center;
import com.webris.ris.enums.Role;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.BranchLogoRepository;
import com.webris.ris.repository.BranchRepository;
import com.webris.ris.repository.CenterRepository;
import com.webris.ris.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Optional;

/**
 * Report header (letterhead) of each branch: logo, name, contact lines, registration, footer,
 * or blank space for pre-printed letterhead paper.
 * The center admin edits any branch; a branch manager edits only their own branch.
 */
@Service
@RequiredArgsConstructor
public class ReportHeaderService {

    private static final long MAX_LOGO_BYTES = 512 * 1024;

    private final BranchRepository branchRepository;
    private final BranchLogoRepository logoRepository;
    private final CenterRepository centerRepository;
    private final BranchService branchService;

    /** Header for a branch of the caller's center; null branch = main branch (older studies). */
    @Transactional
    public ReportHeaderDto get(UserPrincipal caller, Long branchId) {
        Branch b = resolve(caller, branchId);
        return toDto(b, center(b.getCenterId()));
    }

    /** Header used when building a PDF for a study (no caller check: the report check already ran). */
    @Transactional
    public ReportHeaderDto forBranch(Center c, Branch branch) {
        Branch b = branch != null ? branch : branchService.mainBranch(c);
        return toDto(b, c);
    }

    @Transactional(readOnly = true)
    public Optional<BranchLogo> logo(Long branchId) {
        return logoRepository.findById(branchId);
    }

    @Transactional
    public ReportHeaderDto update(UserPrincipal caller, Long branchId, ReportHeaderDto in) {
        Branch b = editable(caller, branchId);
        b.setHeaderTitle(clean(in.getTitle()));
        b.setHeaderTagline(clean(in.getTagline()));
        b.setAddress(clean(in.getAddress()));
        b.setPhone(clean(in.getPhone()));
        b.setHeaderEmail(clean(in.getEmail()));
        b.setHeaderWebsite(clean(in.getWebsite()));
        b.setHeaderRegistration(clean(in.getRegistration()));
        b.setReportFooter(clean(in.getFooter()));
        b.setLetterheadMode("PREPRINTED".equals(in.getLetterheadMode()) ? "PREPRINTED" : "SYSTEM");
        b.setHeaderSpaceMm(in.getHeaderSpaceMm());
        b.setFooterSpaceMm(in.getFooterSpaceMm());
        return toDto(branchRepository.save(b), center(b.getCenterId()));
    }

    @Transactional
    public ReportHeaderDto uploadLogo(UserPrincipal caller, Long branchId, MultipartFile file) throws IOException {
        Branch b = editable(caller, branchId);
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Choose an image file.");
        if (file.getSize() > MAX_LOGO_BYTES) throw new IllegalArgumentException("The logo must be under 500 KB.");
        byte[] data = file.getBytes();
        String type = imageType(data);
        if (type == null) throw new IllegalArgumentException("Upload a PNG or JPG image.");
        logoRepository.save(BranchLogo.builder().branchId(b.getId()).data(data).contentType(type).build());
        b.setLogoVersion(System.currentTimeMillis());
        return toDto(branchRepository.save(b), center(b.getCenterId()));
    }

    @Transactional
    public ReportHeaderDto removeLogo(UserPrincipal caller, Long branchId) {
        Branch b = editable(caller, branchId);
        logoRepository.deleteById(b.getId());
        b.setLogoVersion(null);
        return toDto(branchRepository.save(b), center(b.getCenterId()));
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private Branch resolve(UserPrincipal caller, Long branchId) {
        if (caller.getCenterId() == null) throw new AccessDeniedException("Center users only");
        if (branchId == null) return branchService.mainBranch(center(caller.getCenterId()));
        return branchRepository.findById(branchId)
                .filter(b -> b.getCenterId().equals(caller.getCenterId()))
                .orElseThrow(() -> new ResourceNotFoundException("Branch", "id", branchId));
    }

    private Branch editable(UserPrincipal caller, Long branchId) {
        Branch b = resolve(caller, branchId);
        boolean centerAdmin = Role.CENTER_ADMIN.name().equals(caller.getRole());
        boolean ownBranch = Role.BRANCH_ADMIN.name().equals(caller.getRole()) && b.getId().equals(caller.getBranchId());
        if (!centerAdmin && !ownBranch) {
            throw new AccessDeniedException("You can only change the report header of your own branch");
        }
        return b;
    }

    private Center center(Long id) {
        return centerRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Center", "id", id));
    }

    private static ReportHeaderDto toDto(Branch b, Center c) {
        boolean main = Boolean.TRUE.equals(b.getIsMain());
        return ReportHeaderDto.builder()
                .branchId(b.getId())
                .branchName(b.getName())
                .mainBranch(main)
                .centerName(c.getName())
                .title(b.getHeaderTitle())
                .tagline(b.getHeaderTagline())
                .address(firstNonBlank(b.getAddress(), c.getAddress()))
                .phone(firstNonBlank(b.getPhone(), c.getPhone()))
                .email(b.getHeaderEmail())
                .website(b.getHeaderWebsite())
                .registration(b.getHeaderRegistration())
                .footer(b.getReportFooter())
                .letterheadMode(b.getLetterheadMode() != null ? b.getLetterheadMode() : "SYSTEM")
                .headerSpaceMm(b.getHeaderSpaceMm() != null ? b.getHeaderSpaceMm() : 45)
                .footerSpaceMm(b.getFooterSpaceMm() != null ? b.getFooterSpaceMm() : 20)
                .logoUrl(b.getLogoVersion() != null ? "/api/public/branch-logo/" + b.getId() + "?v=" + b.getLogoVersion() : null)
                .build();
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Checks the file's first bytes; the browser-supplied type is not trusted. */
    private static String imageType(byte[] d) {
        if (d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) return "image/jpeg";
        return null;
    }
}
