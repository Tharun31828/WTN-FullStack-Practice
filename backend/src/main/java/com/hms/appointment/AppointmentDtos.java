package com.hms.appointment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public class AppointmentDtos {

    public record ScheduleRequest(
            @NotNull DayOfWeek dayOfWeek,
            @NotNull LocalTime startTime,
            @NotNull LocalTime endTime,
            @NotNull @Positive Integer slotDurationMinutes,
            Boolean active
    ) {}

    public record ScheduleDto(
            String id,
            String doctorId,
            DayOfWeek dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            Integer slotDurationMinutes,
            boolean active
    ) {}

    public record LeaveRequest(
            @NotNull LocalDate leaveDate,
            String reason
    ) {}

    public record LeaveDto(String id, String doctorId, LocalDate leaveDate, String reason) {}

    public record SlotDto(LocalTime startTime, LocalTime endTime, boolean available, String status) {}

    public record BookAppointmentRequest(
            String patientId, // Optional when PATIENT books for self
            @NotBlank String doctorId,
            @NotNull LocalDate appointmentDate,
            @NotNull LocalTime startTime,
            String reason
    ) {}

    public record RescheduleRequest(
            @NotNull LocalDate appointmentDate,
            @NotNull LocalTime startTime,
            String reason
    ) {}

    public record StatusUpdateRequest(
            @NotBlank String status, // SCHEDULED, COMPLETED, CANCELLED
            String notes,
            String cancellationReason
    ) {}

    public record AppointmentDto(
            String id,
            String patientId,
            String patientName,
            String patientMrn,
            String doctorId,
            String doctorName,
            String departmentId,
            String departmentName,
            LocalDate appointmentDate,
            LocalTime startTime,
            LocalTime endTime,
            String status,
            String reason,
            String cancellationReason,
            String notes,
            Instant createdAt
    ) {}

    public static AppointmentDto toDto(Appointment a) {
        return new AppointmentDto(
                a.getId(), a.getPatient().getId(), a.getPatient().getFullName(), a.getPatient().getMrn(),
                a.getDoctor().getId(), a.getDoctor().getUser().getFullName(),
                a.getDoctor().getDepartment() != null ? a.getDoctor().getDepartment().getId() : null,
                a.getDoctor().getDepartment() != null ? a.getDoctor().getDepartment().getName() : null,
                a.getAppointmentDate(), a.getStartTime(), a.getEndTime(),
                a.getStatus(), a.getReason(), a.getCancellationReason(), a.getNotes(), a.getCreatedAt()
        );
    }

    public static ScheduleDto toScheduleDto(DoctorSchedule s) {
        return new ScheduleDto(s.getId(), s.getDoctor().getId(), s.getDayOfWeek(),
                s.getStartTime(), s.getEndTime(), s.getSlotDurationMinutes(), s.isActive());
    }

    public static LeaveDto toLeaveDto(DoctorLeave l) {
        return new LeaveDto(l.getId(), l.getDoctor().getId(), l.getLeaveDate(), l.getReason());
    }
}
