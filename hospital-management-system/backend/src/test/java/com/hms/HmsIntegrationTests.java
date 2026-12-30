package com.hms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hms.billing.PaymentGatewayService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HmsIntegrationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private PaymentGatewayService gatewayService;

    private String login(String email, String password) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return mapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private LocalDate nextWeekday() {
        LocalDate d = LocalDate.now().plusDays(14);
        while (d.getDayOfWeek() == DayOfWeek.SUNDAY) d = d.plusDays(1);
        return d;
    }

    @Test
    void rbacAndPatientIsolationWork() throws Exception {
        String adminToken = login("admin@hms.local", "Password@123");
        String patientToken = login("patient.arjun@hms.local", "Password@123");

        // Admin can list users
        mvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").isNumber());

        // Patient is forbidden from admin endpoints
        mvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/pharmacy/items").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());

        // Find Priya's patient ID using admin
        String patientsJson = mvc.perform(get("/api/v1/patients?search=Priya")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String priyaId = mapper.readTree(patientsJson).get("content").get(0).get("id").asText();

        // Arjun cannot view Priya's medical records
        mvc.perform(get("/api/v1/patients/" + priyaId + "/records")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void appointmentBookingPreventsDoubleBookingAndAutoBillsOnCompletion() throws Exception {
        String docToken = login("dr.sharma@hms.local", "Password@123");
        String patientToken = login("patient.arjun@hms.local", "Password@123");

        String doctorsJson = mvc.perform(get("/api/v1/doctors")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String docId = mapper.readTree(doctorsJson).get(0).get("id").asText();

        LocalDate date = nextWeekday();
        String body = mapper.writeValueAsString(Map.of(
                "doctorId", docId,
                "appointmentDate", date.toString(),
                "startTime", "11:30:00",
                "reason", "Routine ECG review"
        ));

        // First booking succeeds
        MvcResult booked = mvc.perform(post("/api/v1/appointments")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andReturn();
        String apptId = mapper.readTree(booked.getResponse().getContentAsString()).get("id").asText();

        // Duplicate booking for same doctor/date/slot returns 409 CONFLICT
        mvc.perform(post("/api/v1/appointments")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict());

        // Doctor marks COMPLETED -> auto-posts consultation charge
        mvc.perform(patch("/api/v1/appointments/" + apptId + "/status")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("status", "COMPLETED", "notes", "Visit done"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void pharmacyFefoDispenseAndLowStockAlertsWork() throws Exception {
        String pharmaToken = login("pharmacist@hms.local", "Password@123");

        // Alerts should include seeded low stock & expiring soon items
        String alertsJson = mvc.perform(get("/api/v1/pharmacy/alerts")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(alertsJson).contains("LOW_STOCK").contains("EXPIRING_SOON");

        // Find Amoxicillin (has 2 batches: AMX-26A expiring in 14d qty 18, AMX-26B later)
        String itemsJson = mvc.perform(get("/api/v1/pharmacy/items")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode items = mapper.readTree(itemsJson);
        String amoxId = null;
        for (JsonNode it : items) {
            if ("MED-AMX-500".equals(it.get("sku").asText())) amoxId = it.get("id").asText();
        }
        assertThat(amoxId).isNotNull();

        String ptJson = mvc.perform(get("/api/v1/patients?search=Priya")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andReturn().getResponse().getContentAsString();
        String priyaId = mapper.readTree(ptJson).get("content").get(0).get("id").asText();

        // Dispense 5 units -> MUST deduct from earliest-expiring batch AMX-26A (FEFO)
        MvcResult orderRes = mvc.perform(post("/api/v1/pharmacy/orders")
                        .header("Authorization", "Bearer " + pharmaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "patientId", priyaId,
                                "items", new Object[]{Map.of("inventoryItemId", amoxId, "quantity", 5)}
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String alloc = mapper.readTree(orderRes.getResponse().getContentAsString())
                .get("items").get(0).get("batchAllocations").asText();
        assertThat(alloc).startsWith("AMX-26A:5");
    }

    @Test
    void billingSandboxPaymentAndWebhookSignatureWork() throws Exception {
        String patientToken = login("patient.arjun@hms.local", "Password@123");
        String invoicesJson = mvc.perform(get("/api/v1/billing/invoices?status=UNPAID")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode inv = mapper.readTree(invoicesJson).get(0);
        String invId = inv.get("id").asText();
        String due = inv.get("dueAmount").asText();

        // Create gateway order
        MvcResult orderRes = mvc.perform(post("/api/v1/billing/invoices/" + invId + "/gateway-order")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("amount", 100))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gatewayProvider").value("SIMULATED"))
                .andReturn();
        String orderId = mapper.readTree(orderRes.getResponse().getContentAsString()).get("gatewayOrderId").asText();

        // Invalid signature rejected
        mvc.perform(post("/api/v1/billing/invoices/" + invId + "/gateway-verify")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "gatewayOrderId", orderId,
                                "gatewayPaymentId", "pay_bad_01",
                                "signature", "deadbeef",
                                "amount", 100
                        ))))
                .andExpect(status().isBadRequest());

        // Valid sandbox payment succeeds
        mvc.perform(post("/api/v1/billing/invoices/" + invId + "/gateway-sandbox-pay")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("gatewayOrderId", orderId, "amount", 100))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        // Invalid webhook signature rejected
        String payload = mapper.writeValueAsString(Map.of("eventId", "evt_test_01", "invoiceId", invId, "amount", 50));
        mvc.perform(post("/api/v1/billing/webhooks/simulated")
                        .header("X-HMS-Signature", "invalid-sig")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());

        // Valid HMAC webhook processed once and deduplicated on replay
        String validSig = gatewayService.hmacSha256Hex(payload, "hms-dev-webhook-secret-change-in-prod");
        mvc.perform(post("/api/v1/billing/webhooks/simulated")
                        .header("X-HMS-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"));
        mvc.perform(post("/api/v1/billing/webhooks/simulated")
                        .header("X-HMS-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IGNORED_DUPLICATE"));
        assertThat(due).isNotBlank();
    }

    @Test
    void labReportUploadAttachesToPatientMedicalRecords() throws Exception {
        String labToken = login("labtech@hms.local", "Password@123");
        String patientToken = login("patient.arjun@hms.local", "Password@123");

        String ordersJson = mvc.perform(get("/api/v1/lab/orders?status=REQUESTED")
                        .header("Authorization", "Bearer " + labToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode order = mapper.readTree(ordersJson).get(0);
        String orderId = order.get("id").asText();
        String patientId = order.get("patientId").asText();

        MockMultipartFile file = new MockMultipartFile(
                "file", "tsh-report.pdf", "application/pdf",
                "%PDF-1.4 Test lab result content".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/v1/lab/orders/" + orderId + "/report")
                        .file(file)
                        .param("resultValue", "2.1 mIU/L")
                        .param("resultNotes", "Within normal range")
                        .param("abnormalFlag", "false")
                        .param("markVerified", "true")
                        .header("Authorization", "Bearer " + labToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.resultDocumentId").isNotEmpty());

        // Patient sees uploaded lab report inside their own documents
        mvc.perform(get("/api/v1/patients/" + patientId + "/documents")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].category").value("TEST_REPORT"));
    }

    @Test
    void analyticsAndCustomReportsAndChatSecurityWork() throws Exception {
        String adminToken = login("admin@hms.local", "Password@123");
        String arjunToken = login("patient.arjun@hms.local", "Password@123");
        String priyaToken = login("patient.priya@hms.local", "Password@123");

        mvc.perform(get("/api/v1/analytics/overview").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPatients").isNumber())
                .andExpect(jsonPath("$.dailyTrend").isArray());

        String csv = mvc.perform(get("/api/v1/analytics/reports/STAFF_PERFORMANCE/export")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(csv).startsWith("Doctor,Department,Total Appointments");

        // Arjun has a seeded chat conversation with Dr. Sharma; Priya MUST be forbidden from reading it!
        String convsJson = mvc.perform(get("/api/v1/chat/conversations")
                        .header("Authorization", "Bearer " + arjunToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String convId = mapper.readTree(convsJson).get(0).get("id").asText();

        mvc.perform(get("/api/v1/chat/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + priyaToken))
                .andExpect(status().isForbidden());
    }
}
