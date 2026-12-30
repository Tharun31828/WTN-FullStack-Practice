package com.hms.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hms.billing.BillingDtos.*;
import static com.hms.billing.BillingDtos.toInvoiceDto;
import static com.hms.billing.BillingDtos.toPaymentDto;
import com.hms.common.ApiException;
import com.hms.common.AuditService;
import com.hms.common.HmsProperties;
import com.hms.notification.NotificationEvent;
import com.hms.patient.Patient;
import com.hms.patient.PatientRepository;
import com.hms.security.SecurityUtils;
import com.hms.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BillingService {
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentWebhookLogRepository webhookLogRepository;
    private final PatientRepository patientRepository;
    private final PaymentGatewayService gatewayService;
    private final HmsProperties properties;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public List<InvoiceDto> listInvoices(LocalDate start, LocalDate end, String patientId,
                                         String deptId, String doctorId, String status) {
        String effectivePatientId = patientId;
        if (!SecurityUtils.hasAnyRole("ADMIN", "RECEPTIONIST", "DOCTOR", "PHARMACIST", "LAB_TECH", "NURSE")) {
            UserPrincipal p = SecurityUtils.currentUser();
            Patient own = patientRepository.findByUserId(p.getId())
                    .orElseThrow(() -> ApiException.forbidden("Access denied."));
            effectivePatientId = own.getId();
        }
        return invoiceRepository.search(start, end, effectivePatientId, deptId, doctorId, status)
                .stream().map(BillingDtos::toInvoiceDto).toList();
    }

    public InvoiceDto getInvoice(String id) {
        Invoice inv = findAndAuthorize(id);
        return toInvoiceDto(inv);
    }

    @Transactional
    public InvoiceDto createInvoice(CreateInvoiceRequest req) {
        Patient patient = patientRepository.findById(req.patientId())
                .orElseThrow(() -> ApiException.notFound("Patient not found."));
        Invoice inv = Invoice.builder()
                .invoiceNo(generateInvoiceNo())
                .patient(patient)
                .appointmentId(req.appointmentId())
                .doctorId(req.doctorId())
                .departmentId(req.departmentId())
                .issueDate(LocalDate.now())
                .dueDate(req.dueDate() != null ? req.dueDate() : LocalDate.now().plusDays(15))
                .taxRatePercent(req.taxRatePercent() != null ? req.taxRatePercent() : properties.billing().taxRatePercent())
                .discountAmount(req.discountAmount() != null ? req.discountAmount() : BigDecimal.ZERO)
                .notes(req.notes())
                .status(Invoice.STATUS_UNPAID)
                .build();

        for (LineItemRequest item : req.items()) {
            BigDecimal amount = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            inv.getItems().add(InvoiceLineItem.builder()
                    .invoice(inv)
                    .itemType(item.itemType().toUpperCase())
                    .referenceId(item.referenceId())
                    .description(item.description())
                    .quantity(item.quantity())
                    .unitPrice(item.unitPrice())
                    .amount(amount)
                    .build());
        }
        inv.recalculateTotals();
        Invoice saved = invoiceRepository.save(inv);
        auditService.record("CREATE_INVOICE", "INVOICE", saved.getId(), "Created " + saved.getInvoiceNo() + " total " + saved.getTotalAmount());
        notifyPatient(patient, "Invoice Generated: " + saved.getInvoiceNo(),
                "A new invoice of " + properties.billing().currency() + " " + saved.getTotalAmount() + " has been generated.");
        return toInvoiceDto(saved);
    }

    /**
     * Auto-invoice builder hook called by Appointment, Pharmacy, and Lab modules.
     */
    @Transactional
    public Invoice addAutoCharge(Patient patient, String appointmentId, String doctorId, String departmentId,
                                 String itemType, String referenceId, String description, int quantity, BigDecimal unitPrice) {
        Invoice inv = null;
        if (StringUtils.hasText(appointmentId)) {
            inv = invoiceRepository.findFirstByAppointmentId(appointmentId).orElse(null);
        }
        if (inv == null) {
            inv = invoiceRepository.findFirstByPatientIdAndStatusInOrderByCreatedAtDesc(
                    patient.getId(), List.of(Invoice.STATUS_UNPAID, Invoice.STATUS_PARTIAL)).orElse(null);
        }
        if (inv == null) {
            inv = Invoice.builder()
                    .invoiceNo(generateInvoiceNo())
                    .patient(patient)
                    .appointmentId(appointmentId)
                    .doctorId(doctorId)
                    .departmentId(departmentId)
                    .issueDate(LocalDate.now())
                    .dueDate(LocalDate.now().plusDays(15))
                    .taxRatePercent(properties.billing().taxRatePercent())
                    .discountAmount(BigDecimal.ZERO)
                    .status(Invoice.STATUS_UNPAID)
                    .notes("Auto-generated from hospital visit")
                    .build();
        } else {
            if (inv.getDoctorId() == null && doctorId != null) inv.setDoctorId(doctorId);
            if (inv.getDepartmentId() == null && departmentId != null) inv.setDepartmentId(departmentId);
        }

        // Prevent duplicate posting for same reference item
        boolean alreadyAdded = referenceId != null && inv.getItems().stream()
                .anyMatch(i -> itemType.equals(i.getItemType()) && referenceId.equals(i.getReferenceId()));
        if (!alreadyAdded) {
            BigDecimal amount = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
            inv.getItems().add(InvoiceLineItem.builder()
                    .invoice(inv)
                    .itemType(itemType)
                    .referenceId(referenceId)
                    .description(description)
                    .quantity(quantity)
                    .unitPrice(unitPrice)
                    .amount(amount)
                    .build());
            inv.recalculateTotals();
            inv = invoiceRepository.save(inv);
        }
        return inv;
    }

    @Transactional
    public PaymentDto recordPayment(String invoiceId, RecordPaymentRequest req) {
        Invoice inv = findAndAuthorize(invoiceId);
        if (Invoice.STATUS_CANCELLED.equals(inv.getStatus())) {
            throw ApiException.badRequest("Cannot record payment on a cancelled invoice.");
        }
        if (req.amount().compareTo(inv.getDueAmount()) > 0) {
            throw ApiException.badRequest("Payment amount exceeds remaining due (" + inv.getDueAmount() + ").");
        }
        String ref = StringUtils.hasText(req.gatewayRef())
                ? req.gatewayRef().trim()
                : "PAY-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase();
        Payment payment = applyPayment(inv, req.amount(), req.method().toUpperCase(),
                "MANUAL", null, ref, req.notes());
        return toPaymentDto(payment);
    }

    public GatewayOrderResponse initiateGatewayOrder(String invoiceId, InitiateGatewayOrderRequest req) {
        Invoice inv = findAndAuthorize(invoiceId);
        if (inv.getDueAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw ApiException.badRequest("Invoice is already fully paid.");
        }
        if (req.amount().compareTo(inv.getDueAmount()) > 0) {
            throw ApiException.badRequest("Amount exceeds invoice due amount (" + inv.getDueAmount() + ").");
        }
        return gatewayService.createOrder(inv, req.amount().setScale(2, RoundingMode.HALF_UP));
    }

    @Transactional
    public PaymentDto simulateAndCompleteSandboxPayment(String invoiceId, String gatewayOrderId, BigDecimal amount) {
        if (!"SIMULATED".equals(gatewayService.activeMode())) {
            throw ApiException.badRequest("Sandbox completion is only enabled in SIMULATED gateway mode.");
        }
        Invoice inv = findAndAuthorize(invoiceId);
        String paymentId = "pay_sim_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String sig = gatewayService.computeOrderPaymentSignature(gatewayOrderId, paymentId);
        return verifyGatewayPayment(invoiceId, new VerifyGatewayPaymentRequest(gatewayOrderId, paymentId, sig, amount));
    }

    @Transactional
    public PaymentDto verifyGatewayPayment(String invoiceId, VerifyGatewayPaymentRequest req) {
        Invoice inv = findAndAuthorize(invoiceId);
        if (paymentRepository.findByGatewayRef(req.gatewayPaymentId()).isPresent()) {
            return toPaymentDto(paymentRepository.findByGatewayRef(req.gatewayPaymentId()).get());
        }
        boolean valid = gatewayService.verifyPaymentSignature(req.gatewayOrderId(), req.gatewayPaymentId(), req.signature());
        if (!valid) {
            throw ApiException.badRequest("Payment signature verification failed.");
        }
        if (req.amount().compareTo(inv.getDueAmount()) > 0) {
            throw ApiException.badRequest("Amount exceeds due balance.");
        }
        Payment p = applyPayment(inv, req.amount(), "GATEWAY", gatewayService.activeMode(),
                req.gatewayOrderId(), req.gatewayPaymentId(), "Verified gateway payment");
        return toPaymentDto(p);
    }

    @Transactional
    public Map<String, Object> processWebhook(String provider, String rawBody, String signatureHeader) {
        boolean sigValid = gatewayService.verifyWebhookSignature(rawBody, signatureHeader);
        if (!sigValid) {
            throw ApiException.unauthorized("Invalid webhook HMAC signature.");
        }
        try {
            JsonNode json = objectMapper.readTree(rawBody);
            String eventId = json.path("eventId").asText(UUID.randomUUID().toString());
            if (webhookLogRepository.existsByEventId(eventId)) {
                return Map.of("status", "IGNORED_DUPLICATE", "eventId", eventId);
            }
            webhookLogRepository.save(PaymentWebhookLog.builder()
                    .eventId(eventId)
                    .provider(provider.toUpperCase())
                    .signatureValid(true)
                    .payload(rawBody)
                    .build());

            String invoiceId = json.path("invoiceId").asText(null);
            String paymentRef = json.path("paymentId").asText("wh_" + eventId);
            String orderId = json.path("orderId").asText(null);
            BigDecimal amount = json.has("amount") ? new BigDecimal(json.get("amount").asText()) : null;

            if (invoiceId != null && amount != null && paymentRepository.findByGatewayRef(paymentRef).isEmpty()) {
                Invoice inv = invoiceRepository.findById(invoiceId)
                        .orElseThrow(() -> ApiException.notFound("Invoice not found for webhook."));
                if (amount.compareTo(inv.getDueAmount()) <= 0 && amount.compareTo(BigDecimal.ZERO) > 0) {
                    applyPayment(inv, amount, "GATEWAY", provider.toUpperCase(), orderId, paymentRef, "Webhook settlement");
                }
            }
            return Map.of("status", "PROCESSED", "eventId", eventId);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.badRequest("Malformed webhook payload.");
        }
    }

    public List<PaymentDto> listPayments(String patientId) {
        if (!SecurityUtils.hasAnyRole("ADMIN", "RECEPTIONIST", "DOCTOR")) {
            UserPrincipal p = SecurityUtils.currentUser();
            Patient own = patientRepository.findByUserId(p.getId())
                    .orElseThrow(() -> ApiException.forbidden("Access denied."));
            return paymentRepository.findByInvoicePatientIdOrderByPaidAtDesc(own.getId())
                    .stream().map(BillingDtos::toPaymentDto).toList();
        }
        if (StringUtils.hasText(patientId)) {
            return paymentRepository.findByInvoicePatientIdOrderByPaidAtDesc(patientId)
                    .stream().map(BillingDtos::toPaymentDto).toList();
        }
        return paymentRepository.findAllByOrderByPaidAtDesc()
                .stream().map(BillingDtos::toPaymentDto).toList();
    }

    private Payment applyPayment(Invoice inv, BigDecimal amount, String method, String provider,
                                 String orderId, String ref, String notes) {
        Payment p = paymentRepository.save(Payment.builder()
                .invoice(inv)
                .amount(amount.setScale(2, RoundingMode.HALF_UP))
                .method(method)
                .gatewayProvider(provider)
                .gatewayOrderId(orderId)
                .gatewayRef(ref)
                .status("SUCCESS")
                .notes(notes)
                .build());
        inv.setPaidAmount(inv.getPaidAmount().add(amount));
        inv.recalculateTotals();
        invoiceRepository.save(inv);
        auditService.record("PAYMENT_RECORDED", "INVOICE", inv.getId(),
                "Paid " + amount + " via " + method + " (" + ref + ") on " + inv.getInvoiceNo());
        notifyPatient(inv.getPatient(), "Payment Received: " + inv.getInvoiceNo(),
                "We received " + properties.billing().currency() + " " + amount + ". Remaining due: " + inv.getDueAmount());
        return p;
    }

    private Invoice findAndAuthorize(String invoiceId) {
        Invoice inv = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> ApiException.notFound("Invoice not found."));
        if (SecurityUtils.hasAnyRole("ADMIN", "RECEPTIONIST", "DOCTOR", "NURSE", "PHARMACIST", "LAB_TECH")) {
            return inv;
        }
        UserPrincipal p = SecurityUtils.currentUser();
        if (inv.getPatient().getUser() != null && inv.getPatient().getUser().getId().equals(p.getId())) {
            return inv;
        }
        throw ApiException.forbidden("You can only access your own invoices.");
    }

    private String generateInvoiceNo() {
        String year = String.valueOf(Year.now().getValue());
        long count = invoiceRepository.count() + 1;
        String no;
        do {
            no = String.format("INV-%s-%04d", year, count++);
        } while (invoiceRepository.findByInvoiceNo(no).isPresent());
        return no;
    }

    private void notifyPatient(Patient p, String title, String msg) {
        eventPublisher.publishEvent(new NotificationEvent(
                p.getUser() != null ? p.getUser().getId() : null,
                p.getEmail(),
                p.getPhone(),
                "BILLING",
                title,
                msg
        ));
    }
}
