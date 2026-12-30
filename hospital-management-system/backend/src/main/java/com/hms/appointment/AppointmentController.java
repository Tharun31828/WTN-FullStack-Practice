package com.hms.appointment;

import com.hms.appointment.AppointmentDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AppointmentController {
    private final AppointmentService appointmentService;

    @GetMapping("/doctors/{doctorId}/schedules")
    public List<ScheduleDto> getSchedules(@PathVariable String doctorId) {
        return appointmentService.getDoctorSchedules(doctorId);
    }

    @PutMapping("/doctors/{doctorId}/schedules")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','RECEPTIONIST')")
    public List<ScheduleDto> saveSchedules(@PathVariable String doctorId,
                                           @Valid @RequestBody List<ScheduleRequest> requests) {
        return appointmentService.upsertDoctorSchedules(doctorId, requests);
    }

    @GetMapping("/doctors/{doctorId}/leaves")
    public List<LeaveDto> getLeaves(@PathVariable String doctorId) {
        return appointmentService.getDoctorLeaves(doctorId);
    }

    @PostMapping("/doctors/{doctorId}/leaves")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','RECEPTIONIST')")
    public ResponseEntity<LeaveDto> addLeave(@PathVariable String doctorId, @Valid @RequestBody LeaveRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(appointmentService.addLeave(doctorId, req));
    }

    @DeleteMapping("/leaves/{leaveId}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','RECEPTIONIST')")
    public Map<String, String> removeLeave(@PathVariable String leaveId) {
        appointmentService.removeLeave(leaveId);
        return Map.of("message", "Leave removed.");
    }

    @GetMapping("/doctors/{doctorId}/slots")
    public List<SlotDto> getSlots(@PathVariable String doctorId,
                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return appointmentService.getAvailableSlots(doctorId, date);
    }

    @GetMapping("/appointments")
    public List<AppointmentDto> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(required = false) String doctorId,
            @RequestParam(required = false) String patientId,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String status) {
        return appointmentService.listAppointments(start, end, doctorId, patientId, departmentId, status);
    }

    @PostMapping("/appointments")
    public ResponseEntity<AppointmentDto> book(@Valid @RequestBody BookAppointmentRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(appointmentService.bookAppointment(req));
    }

    @PatchMapping("/appointments/{id}/reschedule")
    public AppointmentDto reschedule(@PathVariable String id, @Valid @RequestBody RescheduleRequest req) {
        return appointmentService.reschedule(id, req);
    }

    @PatchMapping("/appointments/{id}/status")
    public AppointmentDto updateStatus(@PathVariable String id, @Valid @RequestBody StatusUpdateRequest req) {
        return appointmentService.updateStatus(id, req);
    }
}
