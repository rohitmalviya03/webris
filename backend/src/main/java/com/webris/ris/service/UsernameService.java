package com.webris.ris.service;

import com.webris.ris.entity.Center;
import com.webris.ris.repository.CenterRepository;
import com.webris.ris.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Usernames are "name@centercode" (e.g. "priya@sunrise"), so two centers can both have a "priya".
 * Every check here looks across all centers, never only the caller's center.
 */
@Service
@RequiredArgsConstructor
public class UsernameService {

    private final UserRepository userRepository;
    private final CenterRepository centerRepository;

    /** Lower-case letters, digits, dot, dash and underscore; 3–30 characters. */
    public static String cleanBase(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        int at = s.indexOf('@');
        if (at >= 0) s = s.substring(0, at); // a suffix typed by hand is replaced by the real one
        s = s.replaceAll("\\s+", ".").replaceAll("[^a-z0-9._-]", "");
        s = s.replaceAll("^[._-]+|[._-]+$", "");
        return s.length() > 30 ? s.substring(0, 30) : s;
    }

    /** The full username for a new user of this center (or just the base for a user with no center). */
    public String build(String raw, Center center) {
        String base = cleanBase(raw);
        if (base.length() < 3) {
            throw new IllegalArgumentException("Username must have at least 3 letters or numbers (a-z, 0-9, dot, dash).");
        }
        return center != null ? base + "@" + codeFor(center) : base;
    }

    public boolean usernameTaken(String username) {
        return userRepository.countUsernameGlobal(username) > 0;
    }

    public boolean emailTaken(String email) {
        return email != null && !email.isBlank() && userRepository.countEmailGlobal(email.trim()) > 0;
    }

    public boolean mobileTaken(String mobile) {
        return mobile != null && !mobile.isBlank() && userRepository.countMobileGlobal(mobile.trim()) > 0;
    }

    /** The center's code, created and saved the first time it is needed. */
    public String codeFor(Center c) {
        if (c.getCode() != null && !c.getCode().isBlank()) return c.getCode();
        c.setCode(newCode(c.getName()));
        centerRepository.save(c);
        return c.getCode();
    }

    /** "Sunrise Diagnostics" → "sunrise"; "A B Imaging" → "abimaging"; unique by adding 2, 3, … */
    public String newCode(String name) {
        String ascii = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD)
                .replaceAll("[^\\p{ASCII}]", "").toLowerCase(Locale.ROOT);
        String[] words = ascii.split("[^a-z0-9]+");
        StringBuilder b = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            b.append(w);
            if (b.length() >= 4) break;
        }
        String base = b.length() == 0 ? "center" : b.toString();
        if (base.length() > 12) base = base.substring(0, 12);
        String code = base;
        int n = 2;
        while (centerRepository.countCode(code) > 0) code = base + n++;
        return code;
    }
}
