package com.hms.appointment;

import com.hms.appointment.AppointmentDtos.*;
import static com.hms.appointment.AppointmentDtos.toDto;
import static com.hms.appointment.AppointmentDtos.toLeaveDto;
import static com.hms.appointment.AppointmentDtos.toScheduleDto;
import com.hms.billing.BillingService;
import com.hms.common.ApiException;
import com.hms.common.AuditService;
import com.hms.notification.NotificationEvent;
import com.hms.patient.Patient;
import com.hms.patient.PatientRepository;
import com.hms.security.SecurityUtils;
import com.hms.security.UserPrincipal;
import com.hms.user.Doctor;
import com.hms.user.DoctorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AppointmentService {
    private final AppointmentRepository appointmentRepository;
    private final DoctorScheduleRepository scheduleRepository;
    private final DoctorLeaveRepository leaveRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final BillingService billingService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public List<ScheduleDto> getDoctorSchedules(String doctorId) {
        return scheduleRepository.findByDoctorIdOrderByDayOfWeekAsc(doctorId)
                .stream().map(AppointmentDtos::toScheduleDto).toList();
    }

    @Transactional
    public List<ScheduleDto> upsertDoctorSchedules(String doctorId, List<ScheduleRequest> requests) {
        Doctor doctor = authorizeDoctorScheduleEdit(doctorId);
        List<ScheduleDto> result = new ArrayList<>();
        for (ScheduleRequest req : requests) {
            if (!req.endTime().isAfter(req.startTime())) {
                throw ApiException.badRequest("End time must be after start time for " + req.dayOfWeek());
            }
            if (req.slotDurationMinutes() < 10 || req.slotDurationMinutes() > 120) {
                throw ApiException.badRequest("Slot duration must be between 10 and 120 minutes.");
            }
            DoctorSchedule schedule = scheduleRepository.findByDoctorIdAndDayOfWeek(doctorId, req.dayOfWeek())
                    .orElse(DoctorSchedule.builder().doctor(doctor).dayOfWeek(req.dayOfWeek()).build());
            schedule.setStartTime(req.startTime());
            schedule.setEndTime(req.endTime());
            schedule.setSlotDurationMinutes(req.slotDurationMinutes());
            schedule.setActive(req.active() == null || req.active());
            result.add(toScheduleDto(scheduleRepository.save(schedule)));
        }
        auditService.record("UPDATE_SCHEDULE", "DOCTOR", doctorId, "Updated working hours for " + formatDoctorName(doctor));
        return result;
    }

    public List<LeaveDto> getDoctorLeaves(String doctorId) {
        return leaveRepository.findByDoctorIdOrderByLeaveDateAsc(doctorId)
                .stream().map(AppointmentDtos::toLeaveDto).toList();
    }

    @Transactional
    public LeaveDto addLeave(String doctorId, LeaveRequest req) {
        Doctor doctor = authorizeDoctorScheduleEdit(doctorId);
        if (leaveRepository.findByDoctorIdAndLeaveDate(doctorId, req.leaveDate()).isPresent()) {
            throw ApiException.conflict("Leave already marked for " + req.leaveDate());
        }
        DoctorLeave saved = leaveRepository.save(DoctorLeave.builder()
                .doctor(doctor)
                .leaveDate(req.leaveDate())
                .reason(req.reason())
                .build());
        return toLeaveDto(saved);
    }

    @Transactional
    public void removeLeave(String leaveId) {
        DoctorLeave leave = leaveRepository.findById(leaveId)
                .orElseThrow(() -> ApiException.notFound("Leave record not found."));
        authorizeDoctorScheduleEdit(leave.getDoctor().getId());
        leaveRepository.delete(leave);
    }

    public List<SlotDto> getAvailableSlots(String doctorId, LocalDate date) {
        if (!doctorRepository.existsById(doctorId)) {
            throw ApiException.notFound("Doctor not found.");
        }
        if (leaveRepository.findByDoctorIdAndLeaveDate(doctorId, date).isPresent()) {
            return List.of();
        }
        var schedOpt = scheduleRepository.findByDoctorIdAndDayOfWeek(doctorId, date.getDayOfWeek());
        if (schedOpt.isEmpty() || !schedOpt.get().isActive()) {
            return List.of();
        }
        DoctorSchedule sched = schedOpt.get();
        List<Appointment> existing = appointmentRepository.findByDoctorIdAndAppointmentDateOrderByStartTimeAsc(doctorId, date)
                .stream()
                .filter(a -> !Appointment.STATUS_CANCELLED.equals(a.getStatus()))
                .toList();

        List<SlotDto> slots = new ArrayList<>();
        LocalTime cursor = sched.getStartTime();
        int duration = sched.getSlotDurationMinutes();
        while (!cursor.plusMinutes(duration).isAfter(sched.getEndTime())) {
            LocalTime slotStart = cursor;
            LocalTime slotEnd = cursor.plusMinutes(duration);
            boolean booked = existing.stream().anyMatch(a ->
                    a.getStartTime().isBefore(slotEnd) && a.getEndTime().isAfter(slotStart));
            boolean past = date.equals(LocalDate.now()) && slotStart.isBefore(LocalTime.now());
            boolean available = !booked && !past;
            String status = booked ? "BOOKED" : (past ? "PAST" : "AVAILABLE");
            slots.add(new SlotDto(slotStart, slotEnd, available, status));
            cursor = slotEnd;
        }
        return slots;
    }

    public List<AppointmentDto> listAppointments(LocalDate start, LocalDate end, String doctorId,
                                                 String patientId, String deptId, String status) {
        UserPrincipal p = SecurityUtils.currentUser();
        String effPatientId = patientId;
        String effDoctorId = doctorId;

        if (p.hasRole("PATIENT") && p.getRoleNames().size() == 1) {
            Patient own = patientRepository.findByUserId(p.getId())
                    .orElseThrow(() -> ApiException.notFound("Patient profile not found."));
            effPatientId = own.getId();
        } else if (p.hasRole("DOCTOR") && !p.hasRole("ADMIN") && !p.hasRole("RECEPTIONIST") && !StringUtils.hasText(doctorId)) {
            effDoctorId = doctorRepository.findByUserId(p.getId()).map(Doctor::getId).orElse(doctorId);
        }

        return appointmentRepository.search(start, end, effDoctorId, effPatientId, deptId, status)
                .stream().map(AppointmentDtos::toDto).toList();
    }

    @Transactional
    public AppointmentDto bookAppointment(BookAppointmentRequest req) {
        // Pessimistic row lock on Doctor inside transaction guarantees zero double-booking in MySQL
        Doctor doctor = doctorRepository.findByIdForUpdate(req.doctorId())
                .orElseThrow(() -> ApiException.notFound("Doctor not found."));
        Patient patient = resolvePatientForBooking(req.patientId());

        if (req.appointmentDate().isBefore(LocalDate.now())) {
            throw ApiException.badRequest("Cannot book an appointment in the past.");
        }
        if (leaveRepository.findByDoctorIdAndLeaveDate(doctor.getId(), req.appointmentDate()).isPresent()) {
            throw ApiException.conflict("Doctor is on leave on " + req.appointmentDate() + ".");
        }
        DoctorSchedule sched = scheduleRepository.findByDoctorIdAndDayOfWeek(doctor.getId(), req.appointmentDate().getDayOfWeek())
                .filter(DoctorSchedule::isActive)
                .orElseThrow(() -> ApiException.badRequest("Doctor does not consult on " + req.appointmentDate().getDayOfWeek() + "."));

        LocalTime endTime = req.startTime().plusMinutes(sched.getSlotDurationMinutes());
        if (req.startTime().isBefore(sched.getStartTime()) || endTime.isAfter(sched.getEndTime())) {
            throw ApiException.badRequest("Selected time is outside the doctor's working hours ("
                    + sched.getStartTime() + " - " + sched.getEndTime() + ").");
        }
        if (!appointmentRepository.findOverlapping(doctor.getId(), req.appointmentDate(), req.startTime(), endTime, null).isEmpty()) {
            throw ApiException.conflict("That time slot is already booked. Please choose another available slot.");
        }

        Appointment appt = appointmentRepository.save(Appointment.builder()
                .patient(patient)
                .doctor(doctor)
                .appointmentDate(req.appointmentDate())
                .startTime(req.startTime())
                .endTime(endTime)
                .status(Appointment.STATUS_SCHEDULED)
                .reason(req.reason())
                .build());

        auditService.record("BOOK_APPOINTMENT", "APPOINTMENT", appt.getId(),
                patient.getMrn() + " with " + formatDoctorName(doctor) + " on " + appt.getAppointmentDate() + " " + appt.getStartTime());

        notifyBoth(appt, "Appointment Scheduled",
                "Appointment with " + formatDoctorName(doctor) + " is confirmed for "
                        + appt.getAppointmentDate() + " at " + appt.getStartTime() + ".");
        return toDto(appt);
    }

    @Transactional
    public AppointmentDto reschedule(String appointmentId, RescheduleRequest req) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Appointment not found."));
        authorizeAppointmentAccess(appt);
        if (!Appointment.STATUS_SCHEDULED.equals(appt.getStatus())) {
            throw ApiException.badRequest("Only scheduled appointments can be rescheduled.");
        }

        // Lock doctor row to prevent race conditions
        Doctor doctor = doctorRepository.findByIdForUpdate(appt.getDoctor().getId())
                .orElseThrow(() -> ApiException.notFound("Doctor not found."));
        if (req.appointmentDate().isBefore(LocalDate.now())) {
            throw ApiException.badRequest("Cannot reschedule to a past date.");
        }
        if (leaveRepository.findByDoctorIdAndLeaveDate(doctor.getId(), req.appointmentDate()).isPresent()) {
            throw ApiException.conflict("Doctor is on leave on " + req.appointmentDate() + ".");
        }
        DoctorSchedule sched = scheduleRepository.findByDoctorIdAndDayOfWeek(doctor.getId(), req.appointmentDate().getDayOfWeek())
                .filter(DoctorSchedule::isActive)
                .orElseThrow(() -> ApiException.badRequest("Doctor is unavailable on " + req.appointmentDate().getDayOfWeek() + "."));

        LocalTime newEnd = req.startTime().plusMinutes(sched.getSlotDurationMinutes());
        if (req.startTime().isBefore(sched.getStartTime()) || newEnd.isAfter(sched.getEndTime())) {
            throw ApiException.badRequest("Selected slot is outside doctor working hours.");
        }
        if (!appointmentRepository.findOverlapping(doctor.getId(), req.appointmentDate(), req.startTime(), newEnd, appt.getId()).isEmpty()) {
            throw ApiException.conflict("Selected slot is already booked.");
        }

        appt.setAppointmentDate(req.appointmentDate());
        appt.setStartTime(req.startTime());
        appt.setEndTime(newEnd);
        appt.setReminderSent(false);
        if (StringUtils.hasText(req.reason())) appt.setReason(req.reason());
        Appointment saved = appointmentRepository.save(appt);

        auditService.record("RESCHEDULE_APPOINTMENT", "APPOINTMENT", saved.getId(),
                "Rescheduled to " + saved.getAppointmentDate() + " " + saved.getStartTime());
        notifyBoth(saved, "Appointment Rescheduled",
                "Appointment with " + formatDoctorName(doctor) + " moved to "
                        + saved.getAppointmentDate() + " at " + saved.getStartTime() + ".");
        return toDto(saved);
    }

    @Transactional
    public AppointmentDto updateStatus(String appointmentId, StatusUpdateRequest req) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Appointment not found."));
        authorizeAppointmentAccess(appt);

        String target = req.status().trim().toUpperCase();
        if (!List.of(Appointment.STATUS_SCHEDULED, Appointment.STATUS_COMPLETED, Appointment.STATUS_CANCELLED).contains(target)) {
            throw ApiException.badRequest("Invalid status. Allowed: SCHEDULED, COMPLETED, CANCELLED.");
        }
        UserPrincipal actor = SecurityUtils.currentUser();
        boolean isPatientOnly = actor.hasRole("PATIENT") && actor.getRoleNames().size() == 1;
        if (isPatientOnly && !Appointment.STATUS_CANCELLED.equals(target)) {
            throw ApiException.forbidden("Patients can only cancel their own appointments.");
        }

        appt.setStatus(target);
        if (StringUtils.hasText(req.notes())) appt.setNotes(req.notes());
        if (Appointment.STATUS_CANCELLED.equals(target)) {
            appt.setCancellationReason(req.cancellationReason());
        }
        Appointment saved = appointmentRepository.save(appt);

        // Auto-post consultation fee to billing when consultation is completed
        if (Appointment.STATUS_COMPLETED.equals(target)) {
            Doctor doc = saved.getDoctor();
            billingService.addAutoCharge(
                    saved.getPatient(),
                    saved.getId(),
                    doc.getId(),
                    doc.getDepartment() != null ? doc.getDepartment().getId() : null,
                    "CONSULTATION",
                    saved.getId(),
                    "Consultation — " + formatDoctorName(doc),
                    1,
                    doc.getConsultationFee()
            );
            notifyBoth(saved, "Consultation Completed",
                    "Your visit with " + formatDoctorName(doc) + " on " + saved.getAppointmentDate()
                            + " is completed. Invoice has been updated.");
        } else if (Appointment.STATUS_CANCELLED.equals(target)) {
            notifyBoth(saved, "Appointment Cancelled",
                    "Appointment on " + saved.getAppointmentDate() + " at " + saved.getStartTime() + " has been cancelled.");
        }

        auditService.record("APPT_STATUS_" + target, "APPOINTMENT", saved.getId(), "Status updated to " + target);
        return toDto(saved);
    }

    // Daily reminder check at 08:00 AM (no Kafka required!)
    @Scheduled(cron = "0 0 8 * * *")
    public void sendDailyReminders() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        List<Appointment> list = appointmentRepository.findByAppointmentDateAndStatusAndReminderSentFalse(
                tomorrow, Appointment.STATUS_SCHEDULED);
        for (Appointment a : list) {
            Patient p = a.getPatient();
            eventPublisher.publishEvent(new NotificationEvent(
                    p.getUser() != null ? p.getUser().getId() : null,
                    p.getEmail(),
                    p.getPhone(),
                    "APPOINTMENT",
                    "Appointment Reminder — Tomorrow",
                    "Reminder: You have an appointment with " + formatDoctorName(a.getDoctor())
                            + " tomorrow (" + a.getAppointmentDate() + ") at " + a.getStartTime() + "."
            ));
            a.setReminderSent(true);
            appointmentRepository.save(a);
        }
    }

    private Patient resolvePatientForBooking(String patientId) {
        UserPrincipal p = SecurityUtils.currentUser();
        if (p.hasRole("PATIENT") && !SecurityUtils.hasAnyRole("ADMIN", "RECEPTIONIST", "DOCTOR", "NURSE")) {
            return patientRepository.findByUserId(p.getId())
                    .orElseThrow(() -> ApiException.notFound("Patient profile not found."));
        }
        if (!StringUtils.hasText(patientId)) {
            return patientRepository.findByUserId(p.getId())
                    .orElseThrow(() -> ApiException.badRequest("Please select a patient."));
        }
        return patientRepository.findById(patientId)
                .orElseThrow(() -> ApiException.notFound("Patient not found."));
    }

    private Doctor authorizeDoctorScheduleEdit(String doctorId) {
        Doctor doctor = doctorRepository.findById(doctorId)
                .orElseThrow(() -> ApiException.notFound("Doctor not found."));
        UserPrincipal p = SecurityUtils.currentUser();
        boolean isSelf = doctor.getUser().getId().equals(p.getId());
        if (!isSelf && !SecurityUtils.hasAnyRole("ADMIN", "RECEPTIONIST")) {
            throw ApiException.forbidden("You can only modify your own schedule.");
        }
        return doctor;
    }

    private void authorizeAppointmentAccess(Appointment appt) {
        if (SecurityUtils.hasAnyRole("ADMIN", "RECEPTIONIST", "DOCTOR", "NURSE")) return;
        UserPrincipal p = SecurityUtils.currentUser();
        if (appt.getPatient().getUser() != null && appt.getPatient().getUser().getId().equals(p.getId())) return;
        throw ApiException.forbidden("You do not have permission to modify this appointment.");
    }

    private void notifyBoth(Appointment appt, String title, String msg) {
        Patient pt = appt.getPatient();
        eventPublisher.publishEvent(new NotificationEvent(
                pt.getUser() != null ? pt.getUser().getId() : null,
                pt.getEmail(), pt.getPhone(), "APPOINTMENT", title, msg));
        var docUser = appt.getDoctor().getUser();
        eventPublisher.publishEvent(new NotificationEvent(
                docUser.getId(), docUser.getEmail(), docUser.getPhone(),
                "APPOINTMENT", title, "Patient " + pt.getFullName() + ": " + msg));
    }

    private String formatDoctorName(Doctor doc) {
        String name = doc.getUser().getFullName().trim();
        return name.startsWith("Dr.") ? name : "Dr. " + name;
    }
}
