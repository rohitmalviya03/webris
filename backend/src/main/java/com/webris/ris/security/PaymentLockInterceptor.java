package com.webris.ris.security;

import com.webris.ris.entity.PlanInvoice;
import com.webris.ris.exception.PaymentDueException;
import com.webris.ris.service.PaymentLockCache;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * While a centre has an invoice unpaid past its due date, its users can still sign in, see and print everything,
 * but nothing new can be saved (patients, studies, reports, users, settings). Paying and plan pages stay open.
 */
@Component
@RequiredArgsConstructor
public class PaymentLockInterceptor implements HandlerInterceptor {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");

    /** Changes still allowed while paused */
    private static final List<Pattern> OPEN = List.of(
            Pattern.compile("^/auth/login$"),
            Pattern.compile("^/auth/logout$"),
            Pattern.compile("^/auth/users/\\d+/change-password$"),
            Pattern.compile("^/centers/my/plan(/.*)?$"),
            Pattern.compile("^/centers/my/invoices(/.*)?$"),
            Pattern.compile("^/centers/my/payment(/.*)?$"),
            Pattern.compile("^/public/.*$"));

    private final PaymentLockCache lockCache;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String method = request.getMethod();
        if ("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method)) return true;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal user)) return true;
        if (user.getCenterId() == null || "SUPER_ADMIN".equals(user.getRole())) return true;
        String path = request.getServletPath() + (request.getPathInfo() != null ? request.getPathInfo() : "");
        for (Pattern p : OPEN) if (p.matcher(path).matches()) return true;

        Optional<PlanInvoice> blocking = lockCache.blockingInvoice(user.getCenterId());
        if (blocking.isEmpty()) return true;
        PlanInvoice inv = blocking.get();
        boolean overdue = inv.getDueDate() != null && inv.getDueDate().isBefore(java.time.LocalDate.now());
        String what = "Invoice " + inv.getInvoiceNo() + " (" + inr(inv.getTotal()) + ") "
                + (overdue ? "was due on " + inv.getDueDate().format(DATE) : "is not paid yet")
                + ", so new patients, studies and reports are paused until it is paid. ";
        String next = "CENTER_ADMIN".equals(user.getRole())
                ? "Pay it from My Plan to continue. Everything you saved is safe."
                : "Please ask your centre admin to pay it from My Plan. You can still view and print past work.";
        throw new PaymentDueException(what + next, inv.getInvoiceNo());
    }

    private static String inr(BigDecimal v) {
        BigDecimal x = v != null ? v : BigDecimal.ZERO;
        return "₹" + String.format(new Locale("en", "IN"), x.stripTrailingZeros().scale() <= 0 ? "%,.0f" : "%,.2f", x);
    }
}
