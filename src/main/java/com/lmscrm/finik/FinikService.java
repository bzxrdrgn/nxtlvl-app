package com.lmscrm.finik;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Duration;
import java.util.*;

/**
 * Talks to Finik (QR payments, Kyrgyzstan): creates a payment and returns the link to Finik's payment page, and
 * checks that webhooks really come from Finik. Docs: https://www.finik.kg/en/documentation/web-sdk/
 *
 * Settings (environment variables): FINIK_API_KEY, FINIK_PRIVATE_KEY (our RSA key, PEM), FINIK_ACCOUNT_ID,
 * FINIK_PUBLIC_KEY (Finik's key for webhooks, PEM, from their Reference page), FINIK_ENV (prod or beta),
 * FINIK_MERCHANT_NAME (shown to the payer).
 */
@Service
public class FinikService {

    private static final Logger log = LoggerFactory.getLogger(FinikService.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    static final String PATH = "/v1/payment";

    private final String apiKey;
    private final String privateKeyPem;
    private final String accountId;
    private final String publicKeyPem;
    private final String host;
    private final String merchantName;
    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(15)).build();

    public FinikService(@Value("${app.finik.api-key:}") String apiKey,
                        @Value("${app.finik.private-key:}") String privateKeyPem,
                        @Value("${app.finik.account-id:}") String accountId,
                        @Value("${app.finik.public-key:}") String publicKeyPem,
                        @Value("${app.finik.env:prod}") String env,
                        @Value("${app.finik.merchant-name:NXTLVL APP}") String merchantName) {
        this.apiKey = apiKey.trim();
        this.privateKeyPem = privateKeyPem.trim();
        this.accountId = accountId.trim();
        this.publicKeyPem = publicKeyPem.trim();
        this.host = "beta".equalsIgnoreCase(env.trim()) ? "beta.api.acquiring.averspay.kg" : "api.acquiring.averspay.kg";
        this.merchantName = merchantName.isBlank() ? "NXTLVL APP" : merchantName.trim();
    }

    /** True when students can be sent to Finik to pay. */
    public boolean isEnabled() {
        return !apiKey.isEmpty() && !privateKeyPem.isEmpty() && !accountId.isEmpty();
    }

    /** True when payment confirmations from Finik can be checked (and so accepted). */
    public boolean canVerifyWebhooks() { return !publicKeyPem.isEmpty(); }

    public String host() { return host; }

    /** Thrown when Finik can't create the payment; the message is safe to show. */
    public static class FinikException extends RuntimeException {
        public FinikException(String message) { super(message); }
    }

    /** The JSON body of a create-payment request: top-level keys sorted, as the signature expects. */
    static String paymentBody(String accountId, String merchantName, String paymentId, BigDecimal amount,
                              String redirectUrl, String webhookUrl) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("accountId", accountId);
        data.put("name_en", merchantName);
        data.put("webhookUrl", webhookUrl);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("Amount", jsNumber(amount));
        body.put("CardType", "FINIK_QR");
        body.put("Data", data);
        body.put("PaymentId", paymentId);
        body.put("RedirectUrl", redirectUrl);
        return JSON.writeValueAsString(sortTopLevel(body));
    }

    /** Creates the payment at Finik and returns the payment page to send the student to. */
    public String createPayment(String paymentId, BigDecimal amount, String redirectUrl, String webhookUrl) {
        if (!isEnabled()) throw new FinikException("Online payment isn't set up yet.");
        try {
            PrivateKey key = FinikSigner.privateKey(privateKeyPem);
            String body = paymentBody(accountId, merchantName, paymentId, amount, redirectUrl, webhookUrl);
            Map<String, String> apiHeaders = new TreeMap<>();
            apiHeaders.put("x-api-key", apiKey);
            apiHeaders.put("x-api-timestamp", String.valueOf(System.currentTimeMillis()));
            String signature = FinikSigner.sign(FinikSigner.canonical("POST", PATH, host, apiHeaders, body), key);
            HttpRequest.Builder req = HttpRequest.newBuilder(URI.create("https://" + host + PATH))
                    .timeout(Duration.ofSeconds(30))
                    .header("content-type", "application/json")
                    .header("signature", signature)
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            apiHeaders.forEach(req::header);
            HttpResponse<String> res = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
            Optional<String> location = res.headers().firstValue("location");
            if (res.statusCode() / 100 == 3 && location.isPresent()) return location.get();
            log.warn("Finik refused payment {}: HTTP {} {}", paymentId, res.statusCode(), res.body());
            throw new FinikException("Finik couldn't start the payment (error " + res.statusCode() + "). Please try again later.");
        } catch (FinikException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FinikException("Finik didn't answer. Please try again.");
        } catch (Exception e) {
            log.warn("Finik payment {} failed", paymentId, e);
            throw new FinikException("Couldn't reach Finik. Please try again later.");
        }
    }

    /**
     * Checks a webhook's signature. Finik signs with the host it called, so each host the request may have been
     * addressed to is tried (proxies such as Vercel can rewrite Host).
     */
    public boolean verifyWebhook(String method, String path, Collection<String> hosts, Map<String, String> apiHeaders,
                                 String rawBody, String signature) {
        if (!canVerifyWebhooks() || signature == null || signature.isBlank()) return false;
        PublicKey key;
        try {
            key = FinikSigner.publicKey(publicKeyPem);
        } catch (Exception e) {
            log.error("FINIK_PUBLIC_KEY can't be read", e);
            return false;
        }
        List<String> bodies = new ArrayList<>();
        try {
            bodies.add(JSON.writeValueAsString(sortTopLevel(JSON.readValue(rawBody, LinkedHashMap.class))));
        } catch (Exception e) {
            // not JSON: only the raw text can match
        }
        bodies.add(rawBody);
        for (String h : hosts)
            for (String b : bodies)
                if (h != null && !h.isBlank() && FinikSigner.verify(FinikSigner.canonical(method, path, h, apiHeaders, b), signature, key))
                    return true;
        return false;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parse(String rawBody) {
        return JSON.readValue(rawBody, LinkedHashMap.class);
    }

    /** Orders keys like JavaScript's localeCompare does for plain ASCII names (case-insensitive, lower case first). */
    static Map<String, Object> sortTopLevel(Map<?, ?> in) {
        Comparator<String> locale = Comparator.<String, String>comparing(String::toLowerCase)
                .thenComparing(Comparator.reverseOrder());
        Map<String, Object> out = new TreeMap<>(locale);
        in.forEach((k, v) -> out.put(String.valueOf(k), v));
        return new LinkedHashMap<>(out);
    }

    /** Numbers as JavaScript writes them: 1500 rather than 1500.00. */
    static Object jsNumber(BigDecimal amount) {
        BigDecimal a = amount.stripTrailingZeros();
        return a.scale() <= 0 ? (Object) a.longValueExact() : (Object) a.doubleValue();
    }
}
