package com.webris.ris.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.webris.ris.exception.PaymentException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Razorpay Payment Links: https://razorpay.com/docs/api/payments/payment-links/
 * Keys come only from the server's environment (RAZORPAY_KEY_ID / RAZORPAY_KEY_SECRET / RAZORPAY_WEBHOOK_SECRET).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RazorpayService {

    private static final String API = "https://api.razorpay.com/v1";

    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Value("${app.razorpay.key-id:}") private String keyId;
    @Value("${app.razorpay.key-secret:}") private String keySecret;
    @Value("${app.razorpay.webhook-secret:}") private String webhookSecret;

    public boolean configured() {
        return !keyId.isBlank() && !keySecret.isBlank();
    }

    public record Link(String id, String url, String status) {}

    /**
     * Creates a payment link. referenceId must be unique per link in the Razorpay account.
     * Razorpay itself sends nothing (we email the link); after paying, the payer comes back to callbackUrl.
     */
    public Link createLink(BigDecimal amountRupees, String referenceId, String description,
                           String name, String email, String phone, String callbackUrl, Map<String, String> notes) {
        requireConfigured();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", amountRupees.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact());
        body.put("currency", "INR");
        body.put("accept_partial", false);
        body.put("reference_id", referenceId);
        body.put("description", description.length() > 2048 ? description.substring(0, 2048) : description);
        Map<String, Object> customer = new LinkedHashMap<>();
        if (name != null && !name.isBlank()) customer.put("name", name);
        if (email != null && !email.isBlank()) customer.put("email", email);
        String contact = phone == null ? "" : phone.replaceAll("[^0-9+]", "");
        if (contact.length() >= 10) customer.put("contact", contact);
        if (!customer.isEmpty()) body.put("customer", customer);
        body.put("notify", Map.of("sms", false, "email", false));
        body.put("reminder_enable", false);
        // Links stay valid for 30 days
        body.put("expire_by", Instant.now().plus(Duration.ofDays(30)).getEpochSecond());
        body.put("callback_url", callbackUrl);
        body.put("callback_method", "get");
        if (notes != null && !notes.isEmpty()) body.put("notes", notes);
        JsonNode r = call("POST", "/payment_links", body);
        return new Link(r.path("id").asText(), r.path("short_url").asText(), r.path("status").asText());
    }

    public JsonNode getLink(String linkId) {
        requireConfigured();
        return call("GET", "/payment_links/" + linkId, null);
    }

    /** Checks the redirect after paying: HMAC(link_id|reference_id|status|payment_id) with the key secret. */
    public boolean validCallback(String linkId, String referenceId, String status, String paymentId, String signature) {
        if (!configured() || signature == null) return false;
        String payload = nz(linkId) + "|" + nz(referenceId) + "|" + nz(status) + "|" + nz(paymentId);
        return safeEquals(hmac(payload, keySecret), signature);
    }

    public boolean webhookConfigured() {
        return !webhookSecret.isBlank();
    }

    public boolean validWebhook(String rawBody, String signature) {
        if (!webhookConfigured() || signature == null) return false;
        return safeEquals(hmac(rawBody, webhookSecret), signature);
    }

    // ── HTTP ────────────────────────────────────────────────────────────────

    private JsonNode call(String method, String path, Object body) {
        try {
            String auth = Base64.getEncoder().encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(API + path))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Basic " + auth)
                    .header("Content-Type", "application/json");
            if ("POST".equals(method)) {
                b.POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
            } else {
                b.GET();
            }
            HttpResponse<String> res = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode json = objectMapper.readTree(res.body() == null || res.body().isBlank() ? "{}" : res.body());
            if (res.statusCode() >= 300) {
                String desc = json.path("error").path("description").asText("");
                log.warn("Razorpay {} {} failed: HTTP {} {}", method, path, res.statusCode(), desc);
                throw new PaymentException("Razorpay did not accept the request"
                        + (desc.isBlank() ? " (HTTP " + res.statusCode() + ")" : ": " + desc));
            }
            return json;
        } catch (PaymentException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PaymentException("Razorpay did not answer in time. Please try again.");
        } catch (Exception e) {
            log.warn("Razorpay {} {} error: {}", method, path, e.toString());
            throw new PaymentException("Could not reach Razorpay. Please try again in a minute.");
        }
    }

    private void requireConfigured() {
        if (!configured()) throw new PaymentException("Online payment is not set up yet. Add the Razorpay keys on the server.");
    }

    private static String hmac(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not check the payment signature", e);
        }
    }

    private static boolean safeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
