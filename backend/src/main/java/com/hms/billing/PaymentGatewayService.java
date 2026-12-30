package com.hms.billing;

import com.hms.billing.BillingDtos.GatewayOrderResponse;
import com.hms.common.HmsProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentGatewayService {
    private final HmsProperties properties;

    public String activeMode() {
        String mode = properties.billing().paymentGateway().mode();
        return StringUtils.hasText(mode) ? mode.toUpperCase() : "SIMULATED";
    }

    @SuppressWarnings("unchecked")
    public GatewayOrderResponse createOrder(Invoice invoice, BigDecimal amount) {
        var cfg = properties.billing().paymentGateway();
        String mode = activeMode();
        String currency = properties.billing().currency();

        if ("RAZORPAY".equals(mode) && StringUtils.hasText(cfg.razorpayKeyId()) && StringUtils.hasText(cfg.razorpayKeySecret())) {
            String auth = Base64.getEncoder().encodeToString(
                    (cfg.razorpayKeyId() + ":" + cfg.razorpayKeySecret()).getBytes(StandardCharsets.UTF_8));
            long amountPaise = amount.multiply(BigDecimal.valueOf(100)).longValueExact();
            Map<String, Object> body = Map.of(
                    "amount", amountPaise,
                    "currency", currency,
                    "receipt", invoice.getInvoiceNo()
            );
            Map<String, Object> resp = RestClient.create().post()
                    .uri("https://api.razorpay.com/v1/orders")
                    .header("Authorization", "Basic " + auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            String orderId = resp != null ? String.valueOf(resp.get("id")) : "ord_rp_" + UUID.randomUUID().toString().substring(0, 8);
            return new GatewayOrderResponse(invoice.getId(), invoice.getInvoiceNo(), "RAZORPAY",
                    orderId, amount, currency, cfg.razorpayKeyId(), null);
        }

        // Default SIMULATED Sandbox Gateway for instant end-to-end testing without live merchant keys
        String orderId = "ord_sim_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        String demoPayToken = "SIM-EXPECTED";
        return new GatewayOrderResponse(
                invoice.getId(),
                invoice.getInvoiceNo(),
                "SIMULATED",
                orderId,
                amount,
                currency,
                "hms_test_public_key",
                demoPayToken
        );
    }

    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) {
        String secret = resolveSigningSecret();
        String payload = orderId + "|" + paymentId;
        String expected = hmacSha256Hex(payload, secret);
        return constantTimeEquals(expected, signature);
    }

    public String computeOrderPaymentSignature(String orderId, String paymentId) {
        return hmacSha256Hex(orderId + "|" + paymentId, resolveSigningSecret());
    }

    public boolean verifyWebhookSignature(String rawBody, String signatureHeader) {
        if (!StringUtils.hasText(signatureHeader)) return false;
        String secret = properties.billing().paymentGateway().webhookSecret();
        String expected = hmacSha256Hex(rawBody, secret);
        return constantTimeEquals(expected, signatureHeader);
    }

    private String resolveSigningSecret() {
        var cfg = properties.billing().paymentGateway();
        if ("RAZORPAY".equals(activeMode()) && StringUtils.hasText(cfg.razorpayKeySecret())) {
            return cfg.razorpayKeySecret();
        }
        return cfg.webhookSecret();
    }

    public String hmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 computation failed", e);
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.toLowerCase().getBytes(StandardCharsets.UTF_8),
                b.toLowerCase().getBytes(StandardCharsets.UTF_8));
    }
}
