package com.lmscrm.finik;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.*;

/**
 * Finik calls this after a successful payment. It is public (Finik has no sign-in) and only acts on requests that
 * carry a valid Finik signature and a fresh timestamp.
 */
@RestController
public class FinikWebhookController {

    private static final Logger log = LoggerFactory.getLogger(FinikWebhookController.class);
    private static final long MAX_SKEW_MS = 5 * 60 * 1000;

    private final FinikService finik;
    private final CheckoutService checkout;
    private final String baseUrl;

    public FinikWebhookController(FinikService finik, CheckoutService checkout, @Value("${app.base-url:}") String baseUrl) {
        this.finik = finik;
        this.checkout = checkout;
        this.baseUrl = baseUrl.trim();
    }

    @PostMapping("/finik/webhook")
    public ResponseEntity<String> webhook(HttpServletRequest req, @RequestBody(required = false) String body) {
        if (body == null) body = "";
        if (!finik.canVerifyWebhooks()) {
            // Not set up yet: answer with an error so Finik keeps retrying until FINIK_PUBLIC_KEY is added.
            log.error("Finik webhook received but FINIK_PUBLIC_KEY is not set; payment not confirmed yet");
            return ResponseEntity.status(503).body("not configured");
        }
        Map<String, String> apiHeaders = new TreeMap<>();
        for (String name : Collections.list(req.getHeaderNames()))
            if (name.toLowerCase().startsWith("x-api-")) apiHeaders.put(name.toLowerCase(), req.getHeader(name));

        String ts = apiHeaders.get("x-api-timestamp");
        try {
            if (ts == null || Math.abs(System.currentTimeMillis() - Long.parseLong(ts.trim())) > MAX_SKEW_MS)
                return ResponseEntity.status(401).body("stale timestamp");
        } catch (NumberFormatException e) {
            return ResponseEntity.status(401).body("bad timestamp");
        }

        Set<String> hosts = new LinkedHashSet<>();
        hosts.add(req.getHeader("x-forwarded-host"));
        hosts.add(req.getHeader("host"));
        hosts.add(req.getServerName());
        if (!baseUrl.isEmpty()) {
            try { hosts.add(URI.create(baseUrl).getHost()); } catch (IllegalArgumentException ignored) { }
        }
        if (!finik.verifyWebhook(req.getMethod(), req.getRequestURI(), hosts, apiHeaders, body, req.getHeader("signature"))) {
            log.warn("Finik webhook with an invalid signature rejected (hosts tried: {})", hosts);
            return ResponseEntity.status(401).body("invalid signature");
        }
        Map<String, Object> payload;
        try {
            payload = FinikService.parse(body);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("bad json");
        }
        CheckoutService.Outcome outcome = checkout.confirm(payload);
        log.info("Finik webhook handled: {}", outcome);
        return ResponseEntity.ok("ok");
    }
}
