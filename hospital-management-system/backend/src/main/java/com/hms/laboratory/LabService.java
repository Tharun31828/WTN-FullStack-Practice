package com.hms.laboratory;

import com.hms.billing.BillingService;
import com.hms.common.ApiException;
import com.hms.common.AuditService;
import com.hms.common.FileStorageService;
import com.hms.laboratory.LabDtos.*;
import static com.hms.laboratory.LabDtos.toOrderDto;
import static com.hms.laboratory.LabDtos.toTestDto;
import com.hms.notification.NotificationEvent;
import com.hms.patient.MedicalDocument;
import com.hms.patient.MedicalDocumentRepository;
import com.hms.patient.Patient;
import com.hms.patient.PatientRepository;
import com.hms.security.SecurityUtils;
import com.hms.security.UserPrincipal;
import com.hms.user.Doctor;
import com.hms.user.DoctorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.Year;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LabService {
    private static final List<String> VALID_STATUSES = List.of(
            LabOrder.STATUS_REQUESTED,
            LabOrder.STATUS_SAMPLE_COLLECTED,
            LabOrder.STATUS_PROCESSING,
            LabOrder.STATUS_COMPLETED,
            LabOrder.STATUS_VERIFIED
    );

    private final LabTestCatalogRepository catalogRepository;
    private final LabOrderRepository orderRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final MedicalDocumentRepository documentRepository;
    private final FileStorageService fileStorageService;
    private final BillingService billingService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public List<LabTestDto> listTests() {
        return catalogRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(LabDtos::toTestDto).toList();
    }

    @Transactional
    public LabTestDto createTest(LabTestRequest req) {
        if (catalogRepository.findByCodeIgnoreCase(req.code().trim()).isPresent()) {
            throw ApiException.conflict("Lab test code already exists.");
        }
        LabTestCatalog t = catalogRepository.save(LabTestCatalog.builder()
                .code(req.code().trim().toUpperCase())
                .name(req.name().trim())
                .category(req.category() != null ? req.category().toUpperCase() : "GENERAL")
                .sampleType(req.sampleType())
                .referenceRange(req.referenceRange())
                .price(req.price())
                .turnaroundHours(req.turnaroundHours() != null ? req.turnaroundHours() : 24)
                .active(true)
                .build());
        return toTestDto(t);
    }

    public List<LabOrderDto> listOrders(String patientId, String status) {
        UserPrincipal p = SecurityUtils.currentUser();
        if (p.hasRole("PATIENT") && p.getRoleNames().size() == 1) {
            Patient own = patientRepository.findByUserId(p.getId())
                    .orElseThrow(() -> ApiException.forbidden("Patient profile not found."));
            return orderRepository.findByPatientIdOrderByRequestedAtDesc(own.getId())
                    .stream().map(LabDtos::toOrderDto).toList();
        }
        if (StringUtils.hasText(patientId)) {
            return orderRepository.findByPatientIdOrderByRequestedAtDesc(patientId)
                    .stream().map(LabDtos::toOrderDto).toList();
        }
        if (StringUtils.hasText(status)) {
            return orderRepository.findByStatusOrderByRequestedAtDesc(status.toUpperCase())
                    .stream().map(LabDtos::toOrderDto).toList();
        }
        return orderRepository.findAllByOrderByRequestedAtDesc().stream()
                .map(LabDtos::toOrderDto).toList();
    }

    @Transactional
    public LabOrderDto createOrder(CreateLabOrderRequest req) {
        Patient patient = patientRepository.findById(req.patientId())
                .orElseThrow(() -> ApiException.notFound("Patient not found."));
        LabTestCatalog test = catalogRepository.findById(req.testId())
                .orElseThrow(() -> ApiException.notFound("Lab test not found."));
        Doctor doctor = null;
        if (StringUtils.hasText(req.doctorId())) {
            doctor = doctorRepository.findById(req.doctorId()).orElse(null);
        } else {
            doctor = doctorRepository.findByUserId(SecurityUtils.currentUserId()).orElse(null);
        }

        LabOrder order = orderRepository.save(LabOrder.builder()
                .orderNo(String.format("LAB-%s-%04d", Year.now().getValue(), orderRepository.count() + 1))
                .patient(patient)
                .doctor(doctor)
                .test(test)
                .medicalRecordId(req.medicalRecordId())
                .fee(test.getPrice())
                .status(LabOrder.STATUS_REQUESTED)
                .paymentStatus("BILLED")
                .build());

        // Auto-post lab test charge to patient invoice
        var invoice = billingService.addAutoCharge(
                patient, null,
                doctor != null ? doctor.getId() : null,
                doctor != null && doctor.getDepartment() != null ? doctor.getDepartment().getId() : null,
                "LAB_TEST", order.getId(),
                "Lab Test: " + test.getName() + " (" + order.getOrderNo() + ")",
                1, test.getPrice()
        );
        order.setInvoiceId(invoice.getId());
        orderRepository.save(order);

        auditService.record("CREATE_LAB_ORDER", "LAB", order.getId(),
                "Requested " + test.getCode() + " for " + patient.getMrn());
        return toOrderDto(order);
    }

    @Transactional
    public LabOrderDto updateOrder(String orderId, UpdateLabOrderRequest req) {
        LabOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Lab order not found."));
        if (StringUtils.hasText(req.status())) {
            String next = req.status().trim().toUpperCase();
            if (!VALID_STATUSES.contains(next)) {
                throw ApiException.badRequest("Invalid lab status. Allowed: " + VALID_STATUSES);
            }
            order.setStatus(next);
            if (LabOrder.STATUS_VERIFIED.equals(next)) {
                order.setVerifiedBy(SecurityUtils.currentUser().getFullName());
                order.setVerifiedAt(Instant.now());
                notifyResultReady(order);
            }
        }
        if (StringUtils.hasText(req.paymentStatus())) {
            order.setPaymentStatus(req.paymentStatus().trim().toUpperCase());
        }
        if (req.resultValue() != null) order.setResultValue(req.resultValue());
        if (req.resultNotes() != null) order.setResultNotes(req.resultNotes());
        if (req.abnormalFlag() != null) order.setAbnormalFlag(req.abnormalFlag());

        LabOrder saved = orderRepository.save(order);
        auditService.record("UPDATE_LAB_ORDER", "LAB", saved.getId(),
                saved.getOrderNo() + " -> " + saved.getStatus());
        return toOrderDto(saved);
    }

    /**
     * Uploads a lab report directly into the patient's medical record documents (HMS-7.2).
     */
    @Transactional
    public LabOrderDto uploadResultReport(String orderId, MultipartFile file, String resultValue,
                                          String resultNotes, boolean abnormalFlag, boolean markVerified) {
        LabOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Lab order not found."));
        UserPrincipal actor = SecurityUtils.currentUser();
        FileStorageService.StoredFile stored = fileStorageService.store(file, "patients/" + order.getPatient().getId());

        MedicalDocument doc = documentRepository.save(MedicalDocument.builder()
                .patient(order.getPatient())
                .medicalRecordId(order.getMedicalRecordId())
                .labOrderId(order.getId())
                .category("TEST_REPORT")
                .title(order.getTest().getName() + " — " + order.getOrderNo())
                .originalFilename(stored.originalFilename())
                .storageKey(stored.storageKey())
                .contentType(stored.contentType())
                .sizeBytes(stored.sizeBytes())
                .uploadedByUserId(actor.getId())
                .uploadedByName(actor.getFullName())
                .build());

        order.setResultDocumentId(doc.getId());
        if (StringUtils.hasText(resultValue)) order.setResultValue(resultValue);
        if (StringUtils.hasText(resultNotes)) order.setResultNotes(resultNotes);
        order.setAbnormalFlag(abnormalFlag);
        order.setStatus(markVerified ? LabOrder.STATUS_VERIFIED : LabOrder.STATUS_COMPLETED);
        if (markVerified) {
            order.setVerifiedBy(actor.getFullName());
            order.setVerifiedAt(Instant.now());
            notifyResultReady(order);
        }
        LabOrder saved = orderRepository.save(order);
        auditService.record("UPLOAD_LAB_RESULT", "LAB", saved.getId(),
                "Uploaded report " + doc.getOriginalFilename() + " directly to EHR of " + order.getPatient().getMrn());
        return toOrderDto(saved);
    }

    private void notifyResultReady(LabOrder order) {
        Patient p = order.getPatient();
        eventPublisher.publishEvent(new NotificationEvent(
                p.getUser() != null ? p.getUser().getId() : null,
                p.getEmail(), p.getPhone(), "LAB",
                "Lab Report Ready: " + order.getTest().getName(),
                "Your lab test report (" + order.getOrderNo() + ") is verified and available in your medical records."
        ));
        if (order.getDoctor() != null) {
            var docUser = order.getDoctor().getUser();
            eventPublisher.publishEvent(new NotificationEvent(
                    docUser.getId(), docUser.getEmail(), null, "LAB",
                    "Lab Result Verified: " + order.getOrderNo(),
                    "Result for " + p.getFullName() + " (" + order.getTest().getName() + "): "
                            + (order.getResultValue() != null ? order.getResultValue() : "See report")
                            + (order.isAbnormalFlag() ? " [ABNORMAL]" : "")
            ));
        }
    }
}
