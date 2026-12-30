package com.webris.ris.controller;

import com.webris.ris.service.PricingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

/** Super admin: monthly prices of plans and the workstation add-on. */
@RestController
@RequestMapping("/admin/pricing")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PricingController {

    private final PricingService pricingService;

    @GetMapping
    public ResponseEntity<Map<String, BigDecimal>> get() {
        return ResponseEntity.ok(pricingService.getPrices());
    }

    @GetMapping("/recommended")
    public ResponseEntity<Map<String, BigDecimal>> recommended() {
        return ResponseEntity.ok(pricingService.defaultPrices());
    }

    @PutMapping
    public ResponseEntity<Map<String, BigDecimal>> update(@RequestBody Map<String, BigDecimal> prices) {
        return ResponseEntity.ok(pricingService.updatePrices(prices));
    }
}
