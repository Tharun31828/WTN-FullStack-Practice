package com.hms.config;

import com.hms.appointment.*;
import com.hms.billing.*;
import com.hms.common.HmsProperties;
import com.hms.laboratory.*;
import com.hms.notification.*;
import com.hms.patient.*;
import com.hms.pharmacy.*;
import com.hms.user.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements ApplicationRunner {
    private final HmsProperties properties;
    private final PermissionRepository permissionRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;
    private final DoctorScheduleRepository scheduleRepository;
    private final DoctorLeaveRepository leaveRepository;
    private final PatientRepository patientRepository;
    private final MedicalRecordRepository recordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final AppointmentRepository appointmentRepository;
    private final InventoryItemRepository itemRepository;
    private final InventoryBatchRepository batchRepository;
    private final StockMovementRepository movementRepository;
    private final LabTestCatalogRepository labCatalogRepository;
    private final LabOrderRepository labOrderRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationLogRepository logRepository;
    private final ChatConversationRepository chatConvRepository;
    private final ChatMessageRepository chatMsgRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.seed().enabled()) return;
        if (roleRepository.count() > 0 && userRepository.count() > 0) {
            log.info("HMS seed data already present, skipping.");
            return;
        }

        log.info("Seeding initial HMS data...");
        Map<String, Permission> perms = seedPermissions();
        Map<String, Role> roles = seedRoles(perms);
        Map<String, Department> depts = seedDepartments();

        String demoHash = passwordEncoder.encode("Password@123");

        User admin = createUser("admin@hms.local", "Dr. Kavita Rao (Admin)", "+91-9876500001", demoHash, roles.get("ADMIN"));
        User doc1User = createUser("dr.sharma@hms.local", "Dr. Vikram Sharma", "+91-9876500010", demoHash, roles.get("DOCTOR"));
        User doc2User = createUser("dr.patel@hms.local", "Dr. Neha Patel", "+91-9876500011", demoHash, roles.get("DOCTOR"));
        User doc3User = createUser("dr.nair@hms.local", "Dr. Suresh Nair", "+91-9876500012", demoHash, roles.get("DOCTOR"));
        User doc4User = createUser("dr.reddy@hms.local", "Dr. Ananya Reddy", "+91-9876500013", demoHash, roles.get("DOCTOR"));
        User nurse = createUser("nurse.anita@hms.local", "Anita Verma", "+91-9876500020", demoHash, roles.get("NURSE"));
        User reception = createUser("reception@hms.local", "Karthik Menon", "+91-9876500021", demoHash, roles.get("RECEPTIONIST"));
        User pharmacist = createUser("pharmacist@hms.local", "Deepak Joshi", "+91-9876500022", demoHash, roles.get("PHARMACIST"));
        User labTech = createUser("labtech@hms.local", "Sunita Kulkarni", "+91-9876500023", demoHash, roles.get("LAB_TECH"));

        Doctor doc1 = createDoctor(doc1User, depts.get("Cardiology"), "Interventional Cardiologist", "MCI-CARD-1024", "800.00", 12, "OPD-201");
        Doctor doc2 = createDoctor(doc2User, depts.get("General Medicine"), "Internal Medicine Specialist", "MCI-GEN-2041", "500.00", 9, "OPD-104");
        Doctor doc3 = createDoctor(doc3User, depts.get("Pediatrics"), "Senior Pediatrician", "MCI-PED-3088", "600.00", 11, "OPD-112");
        Doctor doc4 = createDoctor(doc4User, depts.get("Orthopedics"), "Orthopedic Surgeon", "MCI-ORT-4190", "750.00", 10, "OPD-305");

        for (Doctor d : List.of(doc1, doc2, doc3, doc4)) {
            seedSchedules(d);
        }
        leaveRepository.save(DoctorLeave.builder()
                .doctor(doc4)
                .leaveDate(LocalDate.now().plusDays(10))
                .reason("National Orthopedics Conference")
                .build());

        User pt1User = createUser("patient.arjun@hms.local", "Arjun Malhotra", "+91-9876501001", demoHash, roles.get("PATIENT"));
        User pt2User = createUser("patient.priya@hms.local", "Priya Deshmukh", "+91-9876501002", demoHash, roles.get("PATIENT"));
        User pt3User = createUser("patient.rohan@hms.local", "Rohan Gupta", "+91-9876501003", demoHash, roles.get("PATIENT"));

        Patient p1 = patientRepository.save(Patient.builder()
                .mrn("MRN-2026-0001").user(pt1User).firstName("Arjun").lastName("Malhotra")
                .dateOfBirth(LocalDate.of(1988, 5, 14)).gender("MALE").bloodGroup("O+")
                .email("patient.arjun@hms.local").phone("+91-9876501001")
                .address("42 Indiranagar, Bengaluru").allergies("Penicillin")
                .insuranceProvider("Star Health").insurancePolicyNo("SH-2026-88190")
                .emergencyContactName("Sneha Malhotra").emergencyContactPhone("+91-9876501991").emergencyContactRelation("Spouse")
                .consentGiven(true).build());

        Patient p2 = patientRepository.save(Patient.builder()
                .mrn("MRN-2026-0002").user(pt2User).firstName("Priya").lastName("Deshmukh")
                .dateOfBirth(LocalDate.of(1994, 11, 2)).gender("FEMALE").bloodGroup("A+")
                .email("patient.priya@hms.local").phone("+91-9876501002")
                .address("18 Koramangala, Bengaluru").allergies("None known")
                .insuranceProvider("HDFC Ergo").insurancePolicyNo("HE-2026-44102")
                .emergencyContactName("Rajesh Deshmukh").emergencyContactPhone("+91-9876501992").emergencyContactRelation("Father")
                .consentGiven(true).build());

        Patient p3 = patientRepository.save(Patient.builder()
                .mrn("MRN-2026-0003").user(pt3User).firstName("Rohan").lastName("Gupta")
                .dateOfBirth(LocalDate.of(1979, 3, 21)).gender("MALE").bloodGroup("B+")
                .email("patient.rohan@hms.local").phone("+91-9876501003")
                .address("77 Jayanagar, Bengaluru").allergies("Sulfa drugs")
                .insuranceProvider("ICICI Lombard").insurancePolicyNo("IL-2026-55213")
                .emergencyContactName("Nisha Gupta").emergencyContactPhone("+91-9876501993").emergencyContactRelation("Spouse")
                .consentGiven(true).build());

        Patient p4 = patientRepository.save(Patient.builder()
                .mrn("MRN-2026-0004").firstName("Meera").lastName("Iyer")
                .dateOfBirth(LocalDate.of(2016, 8, 9)).gender("FEMALE").bloodGroup("AB+")
                .email("meera.parent@example.com").phone("+91-9876501004")
                .address("9 Malleshwaram, Bengaluru").allergies("Dust mites")
                .insuranceProvider("Max Bupa").insurancePolicyNo("MB-2026-77310")
                .emergencyContactName("Srinivas Iyer").emergencyContactPhone("+91-9876501994").emergencyContactRelation("Father")
                .consentGiven(true).build());

        // Pharmacy inventory (including 1 low-stock & 1 expiring soon!)
        InventoryItem amox = seedInventory("MED-AMX-500", "Amoxicillin 500mg", "MEDICINE", "STRIP", 25, "85.00", "Broad-spectrum antibiotic",
                List.of(new BatchSeed("AMX-26A", LocalDate.now().plusDays(14), 18, "55.00", "Cipla"),
                        new BatchSeed("AMX-26B", LocalDate.now().plusMonths(10), 60, "55.00", "Cipla")));
        InventoryItem para = seedInventory("MED-PAR-650", "Paracetamol 650mg", "MEDICINE", "STRIP", 30, "32.00", "Analgesic and antipyretic",
                List.of(new BatchSeed("PAR-26C", LocalDate.now().plusMonths(14), 140, "18.00", "GSK")));
        InventoryItem ator = seedInventory("MED-ATR-20", "Atorvastatin 20mg", "MEDICINE", "STRIP", 20, "140.00", "Cholesterol-lowering statin",
                List.of(new BatchSeed("ATR-26X", LocalDate.now().plusMonths(8), 14, "95.00", "Sun Pharma"))); // Low stock!
        InventoryItem amlo = seedInventory("MED-AML-5", "Amlodipine 5mg", "MEDICINE", "STRIP", 25, "65.00", "Antihypertensive",
                List.of(new BatchSeed("AML-26D", LocalDate.now().plusMonths(12), 85, "40.00", "Dr. Reddy's")));
        InventoryItem oxymeter = seedInventory("EQP-POX-01", "Pulse Oximeter", "EQUIPMENT", "UNIT", 10, "1250.00", "Digital fingertip SpO2 monitor",
                List.of(new BatchSeed("POX-2026", LocalDate.now().plusYears(3), 16, "850.00", "Omron")));
        seedInventory("CON-SYR-5ML", "Disposable Syringe 5ml", "CONSUMABLE", "BOX", 15, "220.00", "Sterile 50-pack syringes",
                List.of(new BatchSeed("SYR-26M", LocalDate.now().plusMonths(18), 42, "150.00", "BD")));

        // Lab test catalog
        LabTestCatalog cbc = labCatalogRepository.save(LabTestCatalog.builder().code("CBC").name("Complete Blood Count").category("HEMATOLOGY").sampleType("Whole Blood").referenceRange("WBC 4.5-11.0 K/uL, Hb 12-17 g/dL").price(new BigDecimal("450.00")).turnaroundHours(6).build());
        LabTestCatalog lipid = labCatalogRepository.save(LabTestCatalog.builder().code("LIPID").name("Lipid Profile Panel").category("BIOCHEMISTRY").sampleType("Serum").referenceRange("Total Cholesterol < 200 mg/dL").price(new BigDecimal("900.00")).turnaroundHours(12).build());
        LabTestCatalog hba1c = labCatalogRepository.save(LabTestCatalog.builder().code("HBA1C").name("HbA1c (Glycated Hemoglobin)").category("BIOCHEMISTRY").sampleType("Whole Blood").referenceRange("4.0% - 5.6%").price(new BigDecimal("650.00")).turnaroundHours(12).build());
        LabTestCatalog tsh = labCatalogRepository.save(LabTestCatalog.builder().code("TSH").name("Thyroid Stimulating Hormone").category("ENDOCRINOLOGY").sampleType("Serum").referenceRange("0.4 - 4.0 mIU/L").price(new BigDecimal("550.00")).turnaroundHours(24).build());
        LabTestCatalog xray = labCatalogRepository.save(LabTestCatalog.builder().code("CXR").name("Chest X-Ray (PA View)").category("RADIOLOGY").sampleType("Imaging").referenceRange("Clear lung fields").price(new BigDecimal("700.00")).turnaroundHours(4).build());
        labCatalogRepository.save(LabTestCatalog.builder().code("LFT").name("Liver Function Test").category("BIOCHEMISTRY").sampleType("Serum").referenceRange("ALT 7-56 U/L, AST 10-40 U/L").price(new BigDecimal("800.00")).turnaroundHours(12).build());

        // Appointments across last 3 weeks + upcoming
        LocalDate today = LocalDate.now();
        Appointment a1 = saveAppt(p1, doc1, today.minusDays(18), LocalTime.of(10, 0), Appointment.STATUS_COMPLETED, "Routine cardiac checkup");
        Appointment a2 = saveAppt(p2, doc2, today.minusDays(14), LocalTime.of(11, 0), Appointment.STATUS_COMPLETED, "Seasonal fever & fatigue");
        Appointment a3 = saveAppt(p3, doc1, today.minusDays(10), LocalTime.of(14, 0), Appointment.STATUS_COMPLETED, "Blood pressure review");
        Appointment a4 = saveAppt(p4, doc3, today.minusDays(7), LocalTime.of(9, 30), Appointment.STATUS_COMPLETED, "Annual vaccination & check");
        Appointment a5 = saveAppt(p1, doc4, today.minusDays(5), LocalTime.of(15, 0), Appointment.STATUS_CANCELLED, "Mild knee discomfort");
        Appointment a6 = saveAppt(p2, doc2, today.minusDays(2), LocalTime.of(10, 30), Appointment.STATUS_COMPLETED, "Follow-up lab consultation");
        saveAppt(p1, doc1, today.plusDays(1), LocalTime.of(10, 0), Appointment.STATUS_SCHEDULED, "Cardiology follow-up & lipid review");
        saveAppt(p3, doc2, today.plusDays(2), LocalTime.of(11, 30), Appointment.STATUS_SCHEDULED, "Diabetes screening follow-up");
        saveAppt(p4, doc3, today.plusDays(3), LocalTime.of(10, 0), Appointment.STATUS_SCHEDULED, "Mild asthma evaluation");

        // Medical records
        MedicalRecord r1 = recordRepository.save(MedicalRecord.builder()
                .patient(p1).doctor(doc1).appointmentId(a1.getId()).visitDate(a1.getAppointmentDate())
                .chiefComplaint("Occasional palpitations on exertion")
                .diagnosis("Mild Hypercholesterolemia")
                .treatmentPlan("Start Atorvastatin 20mg nightly, low-saturated-fat diet, recheck lipid profile in 4 weeks.")
                .notes("ECG normal sinus rhythm. Advised brisk walking 30 min daily.")
                .bloodPressure("128/82 mmHg").heartRate("74 bpm").temperature("98.4 F").outcome("IMPROVING").build());

        recordRepository.save(MedicalRecord.builder()
                .patient(p2).doctor(doc2).appointmentId(a2.getId()).visitDate(a2.getAppointmentDate())
                .chiefComplaint("Fever and body ache for 3 days")
                .diagnosis("Acute Viral Pharyngitis")
                .treatmentPlan("Paracetamol 650mg SOS, hydration, throat lozenges.")
                .notes("No bacterial exudate observed.")
                .bloodPressure("114/76 mmHg").heartRate("88 bpm").temperature("100.8 F").outcome("RECOVERED").build());

        recordRepository.save(MedicalRecord.builder()
                .patient(p3).doctor(doc1).appointmentId(a3.getId()).visitDate(a3.getAppointmentDate())
                .chiefComplaint("Elevated home BP readings")
                .diagnosis("Essential Hypertension (Stage 1)")
                .treatmentPlan("Continue Amlodipine 5mg daily, restrict sodium intake, monitor BP twice daily.")
                .notes("Order HbA1c and Lipid Panel to assess overall cardiovascular risk.")
                .bloodPressure("142/90 mmHg").heartRate("78 bpm").temperature("98.2 F").outcome("FOLLOW_UP").build());

        recordRepository.save(MedicalRecord.builder()
                .patient(p4).doctor(doc3).appointmentId(a4.getId()).visitDate(a4.getAppointmentDate())
                .chiefComplaint("Routine pediatric checkup")
                .diagnosis("Healthy Child — Growth On Track")
                .treatmentPlan("Continue balanced nutrition and routine immunization schedule.")
                .notes("Weight and height in 65th percentile.")
                .bloodPressure("100/65 mmHg").heartRate("92 bpm").temperature("98.4 F").outcome("RECOVERED").build());

        recordRepository.save(MedicalRecord.builder()
                .patient(p2).doctor(doc2).appointmentId(a6.getId()).visitDate(a6.getAppointmentDate())
                .chiefComplaint("Post-fever wellness review")
                .diagnosis("Resolved Viral Illness")
                .treatmentPlan("No active medications needed. Resume normal activity.")
                .notes("CBC parameters within normal reference limits.")
                .bloodPressure("116/74 mmHg").heartRate("72 bpm").temperature("98.3 F").outcome("RECOVERED").build());

        // Active prescriptions ready for pharmacist demo dispensing!
        Prescription rx1 = Prescription.builder()
                .patient(p1).doctor(doc1).medicalRecordId(r1.getId())
                .notes("Take with water after dinner").status("ACTIVE").build();
        rx1.getItems().add(PrescriptionItem.builder().prescription(rx1).inventoryItemId(ator.getId())
                .medicationName("Atorvastatin 20mg").dosage("1 tablet").frequency("Once nightly").durationDays(30).quantity(3).instructions("After dinner").build());
        rx1.getItems().add(PrescriptionItem.builder().prescription(rx1).inventoryItemId(amlo.getId())
                .medicationName("Amlodipine 5mg").dosage("1 tablet").frequency("Once daily").durationDays(30).quantity(2).instructions("Morning").build());
        prescriptionRepository.save(rx1);

        Prescription rx2 = Prescription.builder()
                .patient(p2).doctor(doc2)
                .notes("Take only if fever exceeds 100 F").status("ACTIVE").build();
        rx2.getItems().add(PrescriptionItem.builder().prescription(rx2).inventoryItemId(para.getId())
                .medicationName("Paracetamol 650mg").dosage("1 tablet").frequency("TID SOS").durationDays(5).quantity(2).instructions("After food").build());
        prescriptionRepository.save(rx2);

        // Sample lab orders
        labOrderRepository.save(LabOrder.builder()
                .orderNo("LAB-2026-0001").patient(p1).doctor(doc1).test(lipid).medicalRecordId(r1.getId())
                .status(LabOrder.STATUS_VERIFIED).paymentStatus("PAID").fee(lipid.getPrice())
                .resultValue("Total Cholesterol: 224 mg/dL, LDL: 148 mg/dL").resultNotes("Mildly elevated LDL; continue statin therapy.")
                .abnormalFlag(true).verifiedBy(labTech.getFullName()).verifiedAt(Instant.now().minusSeconds(86400 * 3)).build());
        labOrderRepository.save(LabOrder.builder()
                .orderNo("LAB-2026-0002").patient(p2).doctor(doc2).test(cbc)
                .status(LabOrder.STATUS_VERIFIED).paymentStatus("PAID").fee(cbc.getPrice())
                .resultValue("WBC: 6.8 K/uL, Hb: 13.4 g/dL").resultNotes("Normal hematology profile.")
                .abnormalFlag(false).verifiedBy(labTech.getFullName()).verifiedAt(Instant.now().minusSeconds(86400 * 2)).build());
        labOrderRepository.save(LabOrder.builder()
                .orderNo("LAB-2026-0003").patient(p3).doctor(doc1).test(hba1c)
                .status(LabOrder.STATUS_PROCESSING).paymentStatus("BILLED").fee(hba1c.getPrice()).build());
        labOrderRepository.save(LabOrder.builder()
                .orderNo("LAB-2026-0004").patient(p1).doctor(doc1).test(tsh)
                .status(LabOrder.STATUS_REQUESTED).paymentStatus("BILLED").fee(tsh.getPrice()).build());

        // Invoices & Payments
        Invoice inv1 = buildSeedInvoice("INV-2026-0001", p1, a1.getId(), doc1.getId(), depts.get("Cardiology").getId(),
                today.minusDays(18), "PAID", new BigDecimal("1785.00"),
                List.of(new LineSeed("CONSULTATION", "Cardiology Consultation — Dr. Vikram Sharma", 1, "800.00"),
                        new LineSeed("LAB_TEST", "Lipid Profile Panel (LAB-2026-0001)", 1, "900.00")));
        paymentRepository.save(Payment.builder().invoice(inv1).amount(new BigDecimal("1785.00"))
                .method("GATEWAY").gatewayProvider("SIMULATED").gatewayOrderId("ord_seed_001")
                .gatewayRef("pay_seed_001").status("SUCCESS").notes("Initial demo payment")
                .paidAt(Instant.now().minusSeconds(86400 * 16)).build());

        Invoice inv2 = buildSeedInvoice("INV-2026-0002", p2, a2.getId(), doc2.getId(), depts.get("General Medicine").getId(),
                today.minusDays(14), "PAID", new BigDecimal("997.50"),
                List.of(new LineSeed("CONSULTATION", "Consultation — Dr. Neha Patel", 1, "500.00"),
                        new LineSeed("LAB_TEST", "Complete Blood Count (LAB-2026-0002)", 1, "450.00")));
        paymentRepository.save(Payment.builder().invoice(inv2).amount(new BigDecimal("997.50"))
                .method("UPI").gatewayProvider("MANUAL").gatewayRef("UPI-SEED-002").status("SUCCESS")
                .paidAt(Instant.now().minusSeconds(86400 * 12)).build());

        Invoice inv3 = buildSeedInvoice("INV-2026-0003", p3, a3.getId(), doc1.getId(), depts.get("Cardiology").getId(),
                today.minusDays(10), "PARTIAL", new BigDecimal("600.00"),
                List.of(new LineSeed("CONSULTATION", "Cardiology Consultation — Dr. Vikram Sharma", 1, "800.00"),
                        new LineSeed("LAB_TEST", "HbA1c (LAB-2026-0003)", 1, "650.00")));
        paymentRepository.save(Payment.builder().invoice(inv3).amount(new BigDecimal("600.00"))
                .method("CARD").gatewayProvider("MANUAL").gatewayRef("CARD-SEED-003").status("SUCCESS")
                .paidAt(Instant.now().minusSeconds(86400 * 9)).build());

        buildSeedInvoice("INV-2026-0004", p1, null, doc1.getId(), depts.get("Cardiology").getId(),
                today.minusDays(1), "UNPAID", BigDecimal.ZERO,
                List.of(new LineSeed("LAB_TEST", "Thyroid Stimulating Hormone (LAB-2026-0004)", 1, "550.00"),
                        new LineSeed("TREATMENT", "12-Lead ECG Screening", 1, "600.00")));

        // Seed sample notifications & logs
        notificationRepository.save(Notification.builder()
                .recipientUserId(admin.getId()).category("PHARMACY")
                .title("Low Stock Alert: Atorvastatin 20mg")
                .message("Usable stock (14 STRIP) is below reorder level (20).")
                .build());
        notificationRepository.save(Notification.builder()
                .recipientUserId(pharmacist.getId()).category("PHARMACY")
                .title("Batch Expiring Soon: Amoxicillin 500mg")
                .message("Batch AMX-26A (18 strips) expires within 14 days.")
                .build());
        notificationRepository.save(Notification.builder()
                .recipientUserId(pt1User.getId()).category("LAB")
                .title("Lab Report Ready: Lipid Profile Panel")
                .message("Your report LAB-2026-0001 has been verified by the lab team.")
                .build());
        logRepository.save(NotificationLog.builder()
                .recipientUserId(pt1User.getId()).recipientAddress(pt1User.getEmail())
                .channel("EMAIL").category("LAB").subject("Lab Report Ready: Lipid Profile Panel")
                .body("Your report LAB-2026-0001 is available in your medical records.")
                .status("LOGGED").attemptCount(1).sentAt(Instant.now().minusSeconds(86400 * 2)).build());

        // Seed sample real-time chat conversation
        ChatConversation conv = chatConvRepository.save(ChatConversation.builder()
                .participantA(pt1User).participantB(doc1User)
                .subject("Lipid Profile Follow-up")
                .lastMessagePreview("Please continue Atorvastatin 20mg nightly and bring your readings tomorrow.")
                .lastMessageAt(Instant.now().minusSeconds(3600))
                .build());
        chatMsgRepository.save(ChatMessage.builder().conversation(conv).sender(pt1User)
                .body("Hello Dr. Sharma, I saw my LDL result is 148 mg/dL. Should I adjust my dosage?")
                .read(true).sentAt(Instant.now().minusSeconds(7200)).build());
        chatMsgRepository.save(ChatMessage.builder().conversation(conv).sender(doc1User)
                .body("Please continue Atorvastatin 20mg nightly and bring your readings tomorrow.")
                .read(false).sentAt(Instant.now().minusSeconds(3600)).build());

        // Silence unused warnings for nurse/reception/oxymeter/xray while keeping seed comprehensive
        log.info("HMS seed complete! Users={}, Patients={}, Doctors={}, Nurse={}, Reception={}, Equipment={}, XRay={}",
                userRepository.count(), patientRepository.count(), doctorRepository.count(),
                nurse.getEmail(), reception.getEmail(), oxymeter.getSku(), xray.getCode());
    }

    private Map<String, Permission> seedPermissions() {
        List<String[]> defs = List.of(
                new String[]{"USER_MANAGE", "Create, update, deactivate users"},
                new String[]{"ROLE_MANAGE", "Configure RBAC roles and permissions"},
                new String[]{"PATIENT_READ", "View patient profiles and demographics"},
                new String[]{"PATIENT_WRITE", "Register and update patient details"},
                new String[]{"EHR_READ", "View patient medical records"},
                new String[]{"EHR_WRITE", "Create and edit diagnoses & treatment plans"},
                new String[]{"APPOINTMENT_MANAGE", "Book, reschedule, cancel, complete appointments"},
                new String[]{"SCHEDULE_MANAGE", "Manage doctor working hours & leaves"},
                new String[]{"BILLING_READ", "View invoices and payment histories"},
                new String[]{"BILLING_WRITE", "Create invoices and record payments"},
                new String[]{"ANALYTICS_VIEW", "View dashboard analytics and export reports"},
                new String[]{"PHARMACY_MANAGE", "Manage stock, batches, and dispense prescriptions"},
                new String[]{"LAB_MANAGE", "Process lab orders and upload test reports"},
                new String[]{"CHAT_USE", "Send and receive real-time chat messages"},
                new String[]{"NOTIFICATION_VIEW", "View alerts and notification history"}
        );
        Map<String, Permission> map = new HashMap<>();
        for (String[] d : defs) {
            Permission p = permissionRepository.save(Permission.builder().name(d[0]).description(d[1]).build());
            map.put(d[0], p);
        }
        return map;
    }

    private Map<String, Role> seedRoles(Map<String, Permission> p) {
        Map<String, Role> map = new HashMap<>();
        map.put("ADMIN", roleRepository.save(Role.builder().name("ADMIN").description("Full hospital administration")
                .permissions(new HashSet<>(p.values())).build()));
        map.put("DOCTOR", roleRepository.save(Role.builder().name("DOCTOR").description("Manage schedules, EHR, Rx, lab orders")
                .permissions(pick(p, "PATIENT_READ", "PATIENT_WRITE", "EHR_READ", "EHR_WRITE", "APPOINTMENT_MANAGE", "SCHEDULE_MANAGE", "BILLING_READ", "ANALYTICS_VIEW", "LAB_MANAGE", "CHAT_USE", "NOTIFICATION_VIEW")).build()));
        map.put("NURSE", roleRepository.save(Role.builder().name("NURSE").description("Patient vitals, records, scheduling support")
                .permissions(pick(p, "PATIENT_READ", "PATIENT_WRITE", "EHR_READ", "EHR_WRITE", "APPOINTMENT_MANAGE", "CHAT_USE", "NOTIFICATION_VIEW")).build()));
        map.put("RECEPTIONIST", roleRepository.save(Role.builder().name("RECEPTIONIST").description("Registration, appointments, billing desk")
                .permissions(pick(p, "PATIENT_READ", "PATIENT_WRITE", "APPOINTMENT_MANAGE", "SCHEDULE_MANAGE", "BILLING_READ", "BILLING_WRITE", "ANALYTICS_VIEW", "CHAT_USE", "NOTIFICATION_VIEW")).build()));
        map.put("PHARMACIST", roleRepository.save(Role.builder().name("PHARMACIST").description("Inventory, FEFO dispensing, alerts")
                .permissions(pick(p, "PATIENT_READ", "PHARMACY_MANAGE", "BILLING_READ", "CHAT_USE", "NOTIFICATION_VIEW")).build()));
        map.put("LAB_TECH", roleRepository.save(Role.builder().name("LAB_TECH").description("Lab test workflow & report uploads")
                .permissions(pick(p, "PATIENT_READ", "LAB_MANAGE", "EHR_READ", "CHAT_USE", "NOTIFICATION_VIEW")).build()));
        map.put("PATIENT", roleRepository.save(Role.builder().name("PATIENT").description("Personal records, booking, bills, chat")
                .permissions(pick(p, "EHR_READ", "APPOINTMENT_MANAGE", "BILLING_READ", "CHAT_USE", "NOTIFICATION_VIEW")).build()));
        return map;
    }

    private Set<Permission> pick(Map<String, Permission> p, String... names) {
        Set<Permission> set = new HashSet<>();
        for (String n : names) set.add(p.get(n));
        return set;
    }

    private Map<String, Department> seedDepartments() {
        List<String[]> defs = List.of(
                new String[]{"Cardiology", "Heart & vascular diagnostics and care"},
                new String[]{"General Medicine", "Primary adult care & internal medicine"},
                new String[]{"Pediatrics", "Infant, child, and adolescent care"},
                new String[]{"Orthopedics", "Bone, joint, and sports medicine"},
                new String[]{"Neurology", "Brain, spine, and nerve disorders"},
                new String[]{"Diagnostics", "Pathology, biochemistry & imaging"}
        );
        Map<String, Department> map = new HashMap<>();
        for (String[] d : defs) {
            map.put(d[0], departmentRepository.save(Department.builder().name(d[0]).description(d[1]).active(true).build()));
        }
        return map;
    }

    private User createUser(String email, String name, String phone, String hash, Role role) {
        return userRepository.save(User.builder()
                .email(email).fullName(name).phone(phone).passwordHash(hash)
                .roles(Set.of(role)).active(true).build());
    }

    private Doctor createDoctor(User u, Department d, String spec, String lic, String fee, int exp, String room) {
        return doctorRepository.save(Doctor.builder()
                .user(u).department(d).specialization(spec).licenseNo(lic)
                .consultationFee(new BigDecimal(fee)).experienceYears(exp).roomNumber(room)
                .bio("Dedicated specialist with " + exp + " years of clinical experience.").build());
    }

    private void seedSchedules(Doctor d) {
        for (DayOfWeek day : List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)) {
            scheduleRepository.save(DoctorSchedule.builder()
                    .doctor(d).dayOfWeek(day)
                    .startTime(LocalTime.of(9, 0))
                    .endTime(day == DayOfWeek.SATURDAY ? LocalTime.of(13, 0) : LocalTime.of(17, 0))
                    .slotDurationMinutes(30).active(true).build());
        }
    }

    private InventoryItem seedInventory(String sku, String name, String cat, String unit, int reorder, String price, String desc, List<BatchSeed> batches) {
        InventoryItem item = itemRepository.save(InventoryItem.builder()
                .sku(sku).name(name).category(cat).unit(unit).reorderLevel(reorder)
                .unitPrice(new BigDecimal(price)).description(desc).build());
        for (BatchSeed bs : batches) {
            InventoryBatch b = batchRepository.save(InventoryBatch.builder()
                    .item(item).batchNumber(bs.batchNo).expiryDate(bs.expiry)
                    .quantityOnHand(bs.qty).purchaseCost(new BigDecimal(bs.cost)).manufacturer(bs.mfg).build());
            movementRepository.save(StockMovement.builder()
                    .item(item).batchNumber(b.getBatchNumber()).movementType("STOCK_IN")
                    .quantityDelta(bs.qty).referenceId(b.getId()).reason("Initial stock")
                    .actorEmail("system").build());
        }
        return item;
    }

    private Appointment saveAppt(Patient p, Doctor d, LocalDate date, LocalTime start, String status, String reason) {
        return appointmentRepository.save(Appointment.builder()
                .patient(p).doctor(d).appointmentDate(date).startTime(start).endTime(start.plusMinutes(30))
                .status(status).reason(reason).build());
    }

    private Invoice buildSeedInvoice(String no, Patient p, String apptId, String docId, String deptId,
                                     LocalDate date, String status, BigDecimal paid, List<LineSeed> items) {
        Invoice inv = Invoice.builder()
                .invoiceNo(no).patient(p).appointmentId(apptId).doctorId(docId).departmentId(deptId)
                .issueDate(date).dueDate(date.plusDays(15))
                .taxRatePercent(new BigDecimal("5.00")).discountAmount(BigDecimal.ZERO)
                .paidAmount(paid).status(status).build();
        for (LineSeed ls : items) {
            BigDecimal price = new BigDecimal(ls.unitPrice);
            inv.getItems().add(InvoiceLineItem.builder()
                    .invoice(inv).itemType(ls.type).description(ls.desc)
                    .quantity(ls.qty).unitPrice(price).amount(price.multiply(BigDecimal.valueOf(ls.qty))).build());
        }
        inv.recalculateTotals();
        return invoiceRepository.save(inv);
    }

    private record BatchSeed(String batchNo, LocalDate expiry, int qty, String cost, String mfg) {}
    private record LineSeed(String type, String desc, int qty, String unitPrice) {}
}
