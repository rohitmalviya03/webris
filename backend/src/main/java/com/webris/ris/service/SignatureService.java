package com.webris.ris.service;

import com.webris.ris.entity.Doctor;
import com.webris.ris.entity.DoctorSignature;
import com.webris.ris.enums.Role;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.DoctorRepository;
import com.webris.ris.repository.DoctorSignatureRepository;
import com.webris.ris.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

/**
 * Radiologist signature images. Only the radiologist or the center admin can change one.
 * Images are never public: they are served only to signed-in users of the same center.
 */
@Service
@RequiredArgsConstructor
public class SignatureService {

    private static final long MAX_BYTES = 300 * 1024;

    private final DoctorRepository doctorRepository;
    private final DoctorSignatureRepository signatureRepository;

    @Transactional(readOnly = true)
    public Optional<DoctorSignature> get(Long userId, UserPrincipal caller) {
        Doctor d = doctor(userId, caller);
        return d.getSignatureVersion() == null ? Optional.empty() : signatureRepository.findById(d.getId());
    }

    /** For PDFs: the report check has already run. */
    @Transactional(readOnly = true)
    public Optional<DoctorSignature> forDoctor(Doctor d) {
        return d.getSignatureVersion() == null ? Optional.empty() : signatureRepository.findById(d.getId());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> status(Long userId, UserPrincipal caller) {
        Doctor d = doctor(userId, caller);
        return Map.of("hasSignature", d.getSignatureVersion() != null);
    }

    @Transactional
    public Map<String, Object> upload(Long userId, MultipartFile file, UserPrincipal caller) throws IOException {
        Doctor d = editable(userId, caller);
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Choose an image of the signature.");
        if (file.getSize() > MAX_BYTES) throw new IllegalArgumentException("The signature image must be under 300 KB.");
        byte[] data = file.getBytes();
        String type = imageType(data);
        if (type == null) throw new IllegalArgumentException("Upload a PNG or JPG image.");
        signatureRepository.save(DoctorSignature.builder().doctorId(d.getId()).data(data).contentType(type).build());
        d.setSignatureVersion(System.currentTimeMillis());
        doctorRepository.save(d);
        return Map.of("hasSignature", true);
    }

    @Transactional
    public Map<String, Object> remove(Long userId, UserPrincipal caller) {
        Doctor d = editable(userId, caller);
        signatureRepository.deleteById(d.getId());
        d.setSignatureVersion(null);
        doctorRepository.save(d);
        return Map.of("hasSignature", false);
    }

    private Doctor doctor(Long userId, UserPrincipal caller) {
        Doctor d = doctorRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Radiologist", "userId", userId));
        if (caller.getCenterId() == null || d.getCenter() == null || !d.getCenter().getId().equals(caller.getCenterId())) {
            throw new AccessDeniedException("This radiologist is not in your center");
        }
        if (Role.RADIOLOGIST.name().equals(caller.getRole()) && !caller.getId().equals(userId)) {
            throw new AccessDeniedException("You can only see your own signature");
        }
        return d;
    }

    private Doctor editable(Long userId, UserPrincipal caller) {
        Doctor d = doctor(userId, caller);
        boolean self = caller.getId().equals(userId);
        if (!self && !Role.CENTER_ADMIN.name().equals(caller.getRole())) {
            throw new AccessDeniedException("Only the radiologist or the center admin can change a signature");
        }
        return d;
    }

    private static String imageType(byte[] d) {
        if (d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) return "image/jpeg";
        return null;
    }
}
