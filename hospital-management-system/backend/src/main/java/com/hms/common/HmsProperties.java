package com.hms.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.List;

@ConfigurationProperties(prefix = "hms")
public record HmsProperties(
        Cors cors,
        Jwt jwt,
        Storage storage,
        Billing billing,
        Notifications notifications,
        Pharmacy pharmacy,
        Seed seed
) {
    public record Cors(List<String> allowedOrigins) {}
    public record Jwt(String secret, long accessTokenMinutes, long refreshTokenDays) {}
    public record Storage(String uploadDir, long maxFileSizeBytes) {}
    public record Billing(BigDecimal taxRatePercent, String currency, PaymentGateway paymentGateway) {}
    public record PaymentGateway(String mode, String webhookSecret, String razorpayKeyId, String razorpayKeySecret, String stripeSecretKey) {}
    public record Notifications(boolean emailEnabled, boolean smsEnabled, String twilioAccountSid, String twilioAuthToken, String twilioFromNumber, String fromEmail) {}
    public record Pharmacy(int expiryWarningDays) {}
    public record Seed(boolean enabled) {}
}
