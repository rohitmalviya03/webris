package com.webris.ris.controller;

import com.webris.ris.dto.request.ChangePasswordRequest;
import com.webris.ris.dto.request.LoginRequest;
import com.webris.ris.dto.request.UserCreateRequest;
import com.webris.ris.dto.response.AuthResponse;
import com.webris.ris.dto.response.ChangePasswordResponse;
import com.webris.ris.dto.response.UserCreatedResponse;
import com.webris.ris.dto.response.UserDto;
import com.webris.ris.enums.Role;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final com.webris.ris.repository.CenterRepository centerRepository;
    private final com.webris.ris.service.UsernameService usernameService;

    // ── Public ────────────────────────────────────────────────────────────────

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(authService.login(request, extractClientIp(httpRequest)));
    }

    // ── Protected — require a valid JWT ──────────────────────────────────────

    /**
     * Returns the current user's profile.
     * Guard against null principal (unauthenticated call despite the security config)
     * by returning 401 instead of NPE.
     */
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> getCurrentUser(
            @AuthenticationPrincipal UserPrincipal currentUser) {
        if (currentUser == null) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok(Map.of(
                "id",       currentUser.getId(),
                "username", currentUser.getUsername(),
                "role",     currentUser.getRole(),
                "centerId", currentUser.getCenterId() != null ? currentUser.getCenterId() : ""));
    }

    /**
     * Creates a new user.
     * CENTER_ADMIN can create non-admin roles for their own center only.
     * SUPER_ADMIN can create any non-SUPER_ADMIN role for any center.
     */
    @PostMapping("/users")
    @PreAuthorize("hasRole('SUPER_ADMIN') or (hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN') and principal.centerId != null)")
    public ResponseEntity<UserCreatedResponse> createUser(
            @Valid @RequestBody UserCreateRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        // Use enum comparison — not brittle string literals
        boolean centerAdmin = currentUser.getRole().equals(Role.CENTER_ADMIN.name());
        boolean branchAdmin = currentUser.getRole().equals(Role.BRANCH_ADMIN.name());
        if (centerAdmin) {
            if (request.getRole() == Role.SUPER_ADMIN
                    || request.getRole() == Role.CENTER_ADMIN) {
                return ResponseEntity.status(403).build();
            }
        }
        // BRANCH_ADMIN may only add front-desk users, always in their own branch
        if (branchAdmin && request.getRole() != Role.RECEPTIONIST && request.getRole() != Role.TECHNICIAN) {
            return ResponseEntity.status(403).build();
        }

        // CENTER_ADMIN / BRANCH_ADMIN are locked to their own center; SUPER_ADMIN passes centerId in body
        Long callerCenterId = (centerAdmin || branchAdmin) ? currentUser.getCenterId() : null;
        Long forcedBranchId = branchAdmin ? currentUser.getBranchId() : null;

        return ResponseEntity.ok(authService.createUser(request, callerCenterId, forcedBranchId));
    }

    /**
     * Lists users belonging to the caller's center.
     * Returns UserDto — never the raw User entity (which contains the password hash).
     */
    /** Live check while typing: the full username this name will get, and whether it is free (across all centers). */
    @GetMapping("/users/username-check")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<Map<String, Object>> usernameCheck(@RequestParam String username,
                                                             @AuthenticationPrincipal UserPrincipal currentUser) {
        var center = centerRepository.findById(currentUser.getCenterId()).orElseThrow();
        String base = com.webris.ris.service.UsernameService.cleanBase(username);
        if (base.length() < 3) return ResponseEntity.ok(Map.of("username", "", "available", false));
        String full = usernameService.build(base, center);
        return ResponseEntity.ok(Map.of("username", full, "available", !usernameService.usernameTaken(full)));
    }

    @GetMapping("/users/center")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<List<UserDto>> getCenterUsers(
            @AuthenticationPrincipal UserPrincipal currentUser) {
        Long centerId = currentUser.getCenterId();
        if (centerId == null) {
            // SUPER_ADMIN has no center — let them use /admin/users instead
            return ResponseEntity.ok(List.of());
        }
        if (Role.BRANCH_ADMIN.name().equals(currentUser.getRole())) {
            return ResponseEntity.ok(authService.getUsersByCenter(centerId).stream()
                    .filter(u -> currentUser.getBranchId() != null && currentUser.getBranchId().equals(u.getBranchId()))
                    .toList());
        }
        return ResponseEntity.ok(authService.getUsersByCenter(centerId));
    }

    /**
     * Change or reset a user's password.
     * CENTER_ADMIN can reset passwords only for non-admin users in their own center.
     * SUPER_ADMIN can reset any user's password.
     * Responds with the plain-text password so the admin can hand it to the user.
     */
    @PutMapping("/users/{id}/change-password")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<ChangePasswordResponse> changePassword(
            @PathVariable Long id,
            @Valid @RequestBody ChangePasswordRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(
                authService.changePassword(id, request, currentUser.getCenterId(), currentUser.getRole(),
                        currentUser.getBranchId()));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** Extracts the real client IP, honouring X-Forwarded-For from a reverse proxy. */
    private String extractClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xff)) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
