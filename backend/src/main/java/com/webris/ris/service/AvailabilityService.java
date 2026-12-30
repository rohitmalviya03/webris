package com.webris.ris.service;

import com.webris.ris.dto.request.AvailabilitySlot;
import com.webris.ris.entity.Doctor;
import com.webris.ris.entity.DoctorAvailability;
import com.webris.ris.enums.Role;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.DoctorAvailabilityRepository;
import com.webris.ris.repository.DoctorRepository;
import com.webris.ris.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.TextStyle;
import java.util.*;

/** Weekly reporting hours of radiologists, and whether they are available right now (India time). */
@Service
@RequiredArgsConstructor
public class AvailabilityService {

    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final int MAX_SLOTS = 70;

    private final DoctorAvailabilityRepository repository;
    private final DoctorRepository doctorRepository;

    /** Availability summary shown on the assignment screen. */
    public record Summary(boolean hasSchedule, boolean availableNow, String todayHours, String nextAvailable,
                          List<AvailabilitySlot> weekly) {}

    // ── Read / write ────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AvailabilitySlot> getForUser(Long userId, UserPrincipal caller) {
        Doctor d = doctorForUser(userId, caller, false);
        return toSlots(repository.findByDoctorIdOrderByDayOfWeekAscStartTimeAsc(d.getId()));
    }

    /** Replace the whole weekly schedule. Center admin for any radiologist, or a radiologist for themselves. */
    @Transactional
    public List<AvailabilitySlot> replaceForUser(Long userId, List<AvailabilitySlot> slots, UserPrincipal caller) {
        Doctor d = doctorForUser(userId, caller, true);
        save(d, slots);
        return toSlots(repository.findByDoctorIdOrderByDayOfWeekAscStartTimeAsc(d.getId()));
    }

    /** Used when a radiologist is created. */
    @Transactional
    public void save(Doctor d, List<AvailabilitySlot> slots) {
        List<AvailabilitySlot> list = slots == null ? List.of() : slots;
        if (list.size() > MAX_SLOTS) throw new IllegalArgumentException("Too many time slots.");
        Set<String> seen = new HashSet<>();
        List<DoctorAvailability> rows = new ArrayList<>();
        for (AvailabilitySlot s : list) {
            if (s == null || s.getDayOfWeek() == null || s.getDayOfWeek() < 1 || s.getDayOfWeek() > 7) {
                throw new IllegalArgumentException("Each slot needs a day from Monday to Sunday.");
            }
            LocalTime start = parse(s.getStartTime());
            LocalTime end = parse(s.getEndTime());
            if (start.equals(end)) throw new IllegalArgumentException("A slot's start and end time cannot be the same.");
            if (!seen.add(s.getDayOfWeek() + "|" + start + "|" + end)) continue; // ignore exact duplicates
            rows.add(DoctorAvailability.builder()
                    .doctorId(d.getId())
                    .centerId(d.getCenter() != null ? d.getCenter().getId() : null)
                    .dayOfWeek(s.getDayOfWeek()).startTime(start).endTime(end).build());
        }
        repository.deleteByDoctorId(d.getId());
        repository.flush();
        repository.saveAll(rows);
    }

    // ── Summaries ───────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<Long, Summary> summaries(Collection<Long> doctorIds) {
        Map<Long, List<DoctorAvailability>> byDoctor = new HashMap<>();
        if (!doctorIds.isEmpty()) {
            for (DoctorAvailability a : repository.findByDoctorIdIn(doctorIds)) {
                byDoctor.computeIfAbsent(a.getDoctorId(), k -> new ArrayList<>()).add(a);
            }
        }
        LocalDateTime now = LocalDateTime.now(ZONE);
        Map<Long, Summary> out = new HashMap<>();
        for (Long id : doctorIds) out.put(id, summarise(byDoctor.getOrDefault(id, List.of()), now));
        return out;
    }

    static Summary summarise(List<DoctorAvailability> slots, LocalDateTime now) {
        List<DoctorAvailability> sorted = new ArrayList<>(slots);
        sorted.sort(Comparator.comparing(DoctorAvailability::getDayOfWeek).thenComparing(DoctorAvailability::getStartTime));
        if (sorted.isEmpty()) return new Summary(false, false, null, null, List.of());

        int today = now.getDayOfWeek().getValue();
        int yesterday = today == 1 ? 7 : today - 1;
        LocalTime t = now.toLocalTime();

        boolean availableNow = false;
        for (DoctorAvailability s : sorted) {
            boolean overnight = !s.getEndTime().isAfter(s.getStartTime());
            if (!overnight && s.getDayOfWeek() == today && !t.isBefore(s.getStartTime()) && t.isBefore(s.getEndTime())) availableNow = true;
            if (overnight && s.getDayOfWeek() == today && !t.isBefore(s.getStartTime())) availableNow = true;
            if (overnight && s.getDayOfWeek() == yesterday && t.isBefore(s.getEndTime())) availableNow = true;
        }

        List<String> todayParts = new ArrayList<>();
        for (DoctorAvailability s : sorted) {
            if (s.getDayOfWeek() == today) todayParts.add(fmt(s.getStartTime()) + "–" + fmt(s.getEndTime()));
        }

        String next = null;
        if (!availableNow) {
            for (int add = 0; add < 8 && next == null; add++) {
                int day = ((today - 1 + add) % 7) + 1;
                for (DoctorAvailability s : sorted) {
                    if (s.getDayOfWeek() != day) continue;
                    if (add == 0 && !s.getStartTime().isAfter(t)) continue;
                    String when = add == 0 ? "Today" : add == 1 ? "Tomorrow"
                            : DayOfWeek.of(day).getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
                    next = when + " " + fmt(s.getStartTime());
                    break;
                }
            }
        }
        return new Summary(true, availableNow, todayParts.isEmpty() ? null : String.join(", ", todayParts), next,
                toSlots(sorted));
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private Doctor doctorForUser(Long userId, UserPrincipal caller, boolean write) {
        Doctor d = doctorRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Radiologist", "userId", userId));
        if (caller.getCenterId() == null || d.getCenter() == null || !d.getCenter().getId().equals(caller.getCenterId())) {
            throw new AccessDeniedException("This radiologist is not in your center");
        }
        boolean self = caller.getId().equals(userId);
        boolean admin = Role.CENTER_ADMIN.name().equals(caller.getRole());
        if (Role.RADIOLOGIST.name().equals(caller.getRole()) && !self) {
            throw new AccessDeniedException("You can only see your own hours");
        }
        if (write && !admin && !self) {
            throw new AccessDeniedException("Only the center admin or the radiologist can change these hours");
        }
        return d;
    }

    private static List<AvailabilitySlot> toSlots(List<DoctorAvailability> rows) {
        return rows.stream().map(a -> new AvailabilitySlot(a.getDayOfWeek(), fmt(a.getStartTime()), fmt(a.getEndTime()))).toList();
    }

    private static LocalTime parse(String v) {
        try {
            return LocalTime.parse(v);
        } catch (Exception e) {
            throw new IllegalArgumentException("Use HH:mm for times, e.g. 09:00.");
        }
    }

    private static String fmt(LocalTime t) {
        return String.format("%02d:%02d", t.getHour(), t.getMinute());
    }
}
