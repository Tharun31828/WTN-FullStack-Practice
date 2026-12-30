package com.hms.billing;

import com.hms.billing.BillingDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/billing")
@RequiredArgsConstructor
public class BillingController {
    private final BillingService billingService;
    private final PaymentGatewayService gatewayService;

    @GetMapping("/config")
    public Map<String, String> config() {
        return Map.of("gatewayMode", gatewayService.activeMode());
    }

    @GetMapping("/invoices")
    public List<InvoiceDto> listInvoices(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(required = false) String patientId,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String doctorId,
            @RequestParam(required = false) String status) {
        return billingService.listInvoices(start, end, patientId, departmentId, doctorId, status);
    }

    @GetMapping("/invoices/{id}")
    public InvoiceDto getInvoice(@PathVariable String id) {
        return billingService.getInvoice(id);
    }

    @PostMapping("/invoices")
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','DOCTOR')")
    public ResponseEntity<InvoiceDto> createInvoice(@Valid @RequestBody CreateInvoiceRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(billingService.createInvoice(req));
    }

    @PostMapping("/invoices/{id}/payments")
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST')")
    public ResponseEntity<PaymentDto> recordPayment(@PathVariable String id,
                                                    @Valid @RequestBody RecordPaymentRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(billingService.recordPayment(id, req));
    }

    @PostMapping("/invoices/{id}/gateway-order")
    public GatewayOrderResponse createGatewayOrder(@PathVariable String id,
                                                   @Valid @RequestBody InitiateGatewayOrderRequest req) {
        return billingService.initiateGatewayOrder(id, req);
    }

    @PostMapping("/invoices/{id}/gateway-verify")
    public PaymentDto verifyGatewayPayment(@PathVariable String id,
                                           @Valid @RequestBody VerifyGatewayPaymentRequest req) {
        return billingService.verifyGatewayPayment(id, req);
    }

    @PostMapping("/invoices/{id}/gateway-sandbox-pay")
    public PaymentDto sandboxPay(@PathVariable String id, @RequestBody Map<String, Object> body) {
        String orderId = String.valueOf(body.get("gatewayOrderId"));
        BigDecimal amount = new BigDecimal(String.valueOf(body.get("amount")));
        return billingService.simulateAndCompleteSandboxPayment(id, orderId, amount);
    }

    @PostMapping("/webhooks/{provider}")
    public Map<String, Object> webhook(@PathVariable String provider,
                                       @RequestBody String rawBody,
                                       @RequestHeader(value = "X-HMS-Signature", required = false) String signature) {
        return billingService.processWebhook(provider, rawBody, signature);
    }

    @GetMapping("/payments")
    public List<PaymentDto> listPayments(@RequestParam(required = false) String patientId) {
        return billingService.listPayments(patientId);
    }
}
