package com.hms.analytics;

import com.hms.appointment.Appointment;
import com.hms.appointment.AppointmentRepository;
import com.hms.billing.Invoice;
import com.hms.billing.InvoiceRepository;
import com.hms.laboratory.LabOrder;
import com.hms.laboratory.LabOrderRepository;
import com.hms.patient.MedicalRecord;
import com.hms.patient.MedicalRecordRepository;
import com.hms.patient.PatientRepository;
import com.hms.pharmacy.PharmacyService;
import com.hms.user.Doctor;
import com.hms.user.DoctorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnalyticsService {
    private final AppointmentRepository appointmentRepository;
    private final InvoiceRepository invoiceRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final MedicalRecordRepository recordRepository;
    private final LabOrderRepository labOrderRepository;
    private final PharmacyService pharmacyService;

    public DashboardOverview getOverview(LocalDate start, LocalDate end, String departmentId, String doctorId) {
        LocalDate from = start != null ? start : LocalDate.now().minusDays(30);
        LocalDate to = end != null ? end : LocalDate.now();

        List<Appointment> appts = appointmentRepository.search(from, to, doctorId, null, departmentId, null);
        List<Invoice> invoices = invoiceRepository.search(from, to, null, departmentId, doctorId, null);
        List<MedicalRecord> records = recordRepository.findForAnalytics(from, to, departmentId, doctorId);

        BigDecimal totalBilled = invoices.stream().map(Invoice::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCollected = invoices.stream().map(Invoice::getPaidAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalDues = invoices.stream().map(Invoice::getDueAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        long scheduled = appts.stream().filter(a -> Appointment.STATUS_SCHEDULED.equals(a.getStatus())).count();
        long completed = appts.stream().filter(a -> Appointment.STATUS_COMPLETED.equals(a.getStatus())).count();
        long cancelled = appts.stream().filter(a -> Appointment.STATUS_CANCELLED.equals(a.getStatus())).count();

        long pendingLabs = labOrderRepository.countByStatusIn(
                List.of(LabOrder.STATUS_REQUESTED, LabOrder.STATUS_SAMPLE_COLLECTED, LabOrder.STATUS_PROCESSING));
        long pharmacyAlerts = pharmacyService.getAlerts().size();

        // Daily trend (appointments & revenue)
        Map<LocalDate, Long> apptByDay = appts.stream()
                .collect(Collectors.groupingBy(Appointment::getAppointmentDate, TreeMap::new, Collectors.counting()));
        Map<LocalDate, BigDecimal> revByDay = invoices.stream()
                .collect(Collectors.groupingBy(Invoice::getIssueDate, TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, Invoice::getPaidAmount, BigDecimal::add)));
        Set<LocalDate> allDates = new TreeSet<>();
        allDates.addAll(apptByDay.keySet());
        allDates.addAll(revByDay.keySet());
        List<DailyTrendPoint> dailyTrend = allDates.stream()
                .map(d -> new DailyTrendPoint(d.toString(), apptByDay.getOrDefault(d, 0L),
                        revByDay.getOrDefault(d, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)))
                .toList();

        // Department appointment breakdown
        Map<String, Long> deptCounts = appts.stream()
                .collect(Collectors.groupingBy(
                        a -> a.getDoctor().getDepartment() != null ? a.getDoctor().getDepartment().getName() : "Unassigned",
                        Collectors.counting()));
        List<NameValue> byDepartment = deptCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new NameValue(e.getKey(), BigDecimal.valueOf(e.getValue())))
                .toList();

        // Status breakdown
        List<NameValue> byStatus = List.of(
                new NameValue("SCHEDULED", BigDecimal.valueOf(scheduled)),
                new NameValue("COMPLETED", BigDecimal.valueOf(completed)),
                new NameValue("CANCELLED", BigDecimal.valueOf(cancelled))
        );

        // Outcome breakdown
        Map<String, Long> outcomeMap = records.stream()
                .collect(Collectors.groupingBy(r -> r.getOutcome() != null ? r.getOutcome() : "UNSPECIFIED", Collectors.counting()));
        List<NameValue> outcomes = outcomeMap.entrySet().stream()
                .map(e -> new NameValue(e.getKey(), BigDecimal.valueOf(e.getValue())))
                .toList();

        return new DashboardOverview(
                from.toString(), to.toString(),
                totalBilled.setScale(2, RoundingMode.HALF_UP),
                totalCollected.setScale(2, RoundingMode.HALF_UP),
                totalDues.setScale(2, RoundingMode.HALF_UP),
                appts.size(), scheduled, completed, cancelled,
                patientRepository.count(),
                doctorRepository.countActive(),
                pendingLabs,
                pharmacyAlerts,
                dailyTrend, byDepartment, byStatus, outcomes
        );
    }

    public CustomReport generateCustomReport(String type, LocalDate start, LocalDate end,
                                             String departmentId, String doctorId) {
        LocalDate from = start != null ? start : LocalDate.now().minusDays(30);
        LocalDate to = end != null ? end : LocalDate.now();
        String norm = type == null ? "STAFF_PERFORMANCE" : type.trim().toUpperCase();

        return switch (norm) {
            case "RESOURCE_UTILIZATION" -> buildResourceUtilization(from, to, departmentId, doctorId);
            case "PATIENT_OUTCOMES" -> buildPatientOutcomes(from, to, departmentId, doctorId);
            default -> buildStaffPerformance(from, to, departmentId, doctorId);
        };
    }

    public String toCsv(CustomReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", report.columns().stream().map(this::csvEscape).toList())).append("\n");
        for (Map<String, Object> row : report.rows()) {
            List<String> cells = report.columns().stream()
                    .map(col -> csvEscape(String.valueOf(row.getOrDefault(col, ""))))
                    .toList();
            sb.append(String.join(",", cells)).append("\n");
        }
        return sb.toString();
    }

    private CustomReport buildStaffPerformance(LocalDate from, LocalDate to, String deptId, String doctorId) {
        List<Doctor> doctors = doctorRepository.findAllActive().stream()
                .filter(d -> (deptId == null || deptId.isBlank() || (d.getDepartment() != null && deptId.equals(d.getDepartment().getId()))))
                .filter(d -> (doctorId == null || doctorId.isBlank() || doctorId.equals(d.getId())))
                .toList();
        List<Appointment> appts = appointmentRepository.search(from, to, doctorId, null, deptId, null);
        List<Invoice> invoices = invoiceRepository.search(from, to, null, deptId, doctorId, null);

        List<String> cols = List.of("Doctor", "Department", "Total Appointments", "Completed", "Cancelled", "Completion Rate %", "Revenue Billed");
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Doctor d : doctors) {
            List<Appointment> docAppts = appts.stream().filter(a -> a.getDoctor().getId().equals(d.getId())).toList();
            long comp = docAppts.stream().filter(a -> Appointment.STATUS_COMPLETED.equals(a.getStatus())).count();
            long canc = docAppts.stream().filter(a -> Appointment.STATUS_CANCELLED.equals(a.getStatus())).count();
            double rate = docAppts.isEmpty() ? 0 : (comp * 100.0 / docAppts.size());
            BigDecimal rev = invoices.stream().filter(i -> d.getId().equals(i.getDoctorId()))
                    .map(Invoice::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("Doctor", d.getUser().getFullName());
            r.put("Department", d.getDepartment() != null ? d.getDepartment().getName() : "—");
            r.put("Total Appointments", docAppts.size());
            r.put("Completed", comp);
            r.put("Cancelled", canc);
            r.put("Completion Rate %", String.format("%.1f", rate));
            r.put("Revenue Billed", rev.setScale(2, RoundingMode.HALF_UP).toString());
            rows.add(r);
        }
        return new CustomReport("STAFF_PERFORMANCE", "Staff Performance Report", from.toString(), to.toString(), cols, rows);
    }

    private CustomReport buildResourceUtilization(LocalDate from, LocalDate to, String deptId, String doctorId) {
        List<Appointment> appts = appointmentRepository.search(from, to, doctorId, null, deptId, null);
        List<Invoice> invoices = invoiceRepository.search(from, to, null, deptId, doctorId, null);

        Map<String, List<Appointment>> byDept = appts.stream().collect(Collectors.groupingBy(
                a -> a.getDoctor().getDepartment() != null ? a.getDoctor().getDepartment().getName() : "Unassigned"));

        long totalDays = Math.max(1, from.until(to).getDays() + 1);
        List<String> cols = List.of("Department", "Active Doctors", "Booked Slots", "Completed Visits", "Avg Visits / Day", "Revenue Collected");
        List<Map<String, Object>> rows = new ArrayList<>();
        for (var entry : byDept.entrySet()) {
            String deptName = entry.getKey();
            List<Appointment> list = entry.getValue();
            long activeDocs = list.stream().map(a -> a.getDoctor().getId()).distinct().count();
            long comp = list.stream().filter(a -> Appointment.STATUS_COMPLETED.equals(a.getStatus())).count();
            Set<String> deptIds = list.stream()
                    .map(a -> a.getDoctor().getDepartment() != null ? a.getDoctor().getDepartment().getId() : "")
                    .collect(Collectors.toSet());
            BigDecimal collected = invoices.stream()
                    .filter(i -> deptIds.contains(i.getDepartmentId()))
                    .map(Invoice::getPaidAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("Department", deptName);
            r.put("Active Doctors", activeDocs);
            r.put("Booked Slots", list.size());
            r.put("Completed Visits", comp);
            r.put("Avg Visits / Day", String.format("%.2f", list.size() / (double) totalDays));
            r.put("Revenue Collected", collected.setScale(2, RoundingMode.HALF_UP).toString());
            rows.add(r);
        }
        return new CustomReport("RESOURCE_UTILIZATION", "Resource Utilization Report", from.toString(), to.toString(), cols, rows);
    }

    private CustomReport buildPatientOutcomes(LocalDate from, LocalDate to, String deptId, String doctorId) {
        List<MedicalRecord> records = recordRepository.findForAnalytics(from, to, deptId, doctorId);
        Map<String, Long> counts = records.stream().collect(Collectors.groupingBy(
                r -> r.getOutcome() != null ? r.getOutcome() : "UNSPECIFIED", Collectors.counting()));
        long total = records.size();

        List<String> cols = List.of("Outcome", "Patient Cases", "Share %", "Top Diagnosis");
        List<Map<String, Object>> rows = new ArrayList<>();
        for (var entry : counts.entrySet()) {
            String outcome = entry.getKey();
            String topDiag = records.stream()
                    .filter(r -> outcome.equals(r.getOutcome() != null ? r.getOutcome() : "UNSPECIFIED"))
                    .collect(Collectors.groupingBy(MedicalRecord::getDiagnosis, Collectors.counting()))
                    .entrySet().stream().max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey).orElse("—");
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("Outcome", outcome);
            r.put("Patient Cases", entry.getValue());
            r.put("Share %", total == 0 ? "0.0" : String.format("%.1f", entry.getValue() * 100.0 / total));
            r.put("Top Diagnosis", topDiag);
            rows.add(r);
        }
        return new CustomReport("PATIENT_OUTCOMES", "Patient Outcomes Report", from.toString(), to.toString(), cols, rows);
    }

    private String csvEscape(String value) {
        String s = value == null ? "" : value;
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    public record DailyTrendPoint(String date, long appointments, BigDecimal revenue) {}
    public record NameValue(String name, BigDecimal value) {}
    public record DashboardOverview(
            String startDate,
            String endDate,
            BigDecimal totalBilled,
            BigDecimal totalCollected,
            BigDecimal pendingDues,
            long totalAppointments,
            long scheduledAppointments,
            long completedAppointments,
            long cancelledAppointments,
            long totalPatients,
            long activeDoctors,
            long pendingLabOrders,
            long pharmacyAlerts,
            List<DailyTrendPoint> dailyTrend,
            List<NameValue> appointmentsByDepartment,
            List<NameValue> appointmentsByStatus,
            List<NameValue> patientOutcomes
    ) {}

    public record CustomReport(
            String type,
            String title,
            String startDate,
            String endDate,
            List<String> columns,
            List<Map<String, Object>> rows
    ) {}
}
