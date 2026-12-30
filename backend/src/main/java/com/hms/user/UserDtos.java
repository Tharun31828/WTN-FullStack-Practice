package com.hms.user;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public class UserDtos {

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 6, max = 100) String password,
            @Size(max = 30) String phone,
            LocalDate dateOfBirth,
            String gender,
            String bloodGroup,
            String address,
            String emergencyContactName,
            String emergencyContactPhone
    ) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record AuthResponse(
            String accessToken,
            String refreshToken,
            long expiresInSeconds,
            UserSummary user
    ) {}

    public record UserSummary(
            String id,
            String email,
            String fullName,
            String phone,
            boolean active,
            Set<String> roles,
            Set<String> permissions,
            String doctorId,
            String patientId,
            Instant createdAt
    ) {}

    public record CreateUserRequest(
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 6, max = 100) String password,
            String phone,
            @NotEmpty Set<String> roles,
            // Optional doctor metadata when role includes DOCTOR
            String departmentId,
            String specialization,
            String licenseNo,
            BigDecimal consultationFee,
            Integer experienceYears,
            String roomNumber,
            // Optional patient metadata when role includes PATIENT
            LocalDate dateOfBirth,
            String gender,
            String bloodGroup
    ) {}

    public record UpdateUserRequest(
            @NotBlank @Size(min = 2, max = 150) String fullName,
            String phone,
            Boolean active,
            String newPassword,
            Set<String> roles,
            String departmentId,
            String specialization,
            String licenseNo,
            BigDecimal consultationFee,
            Integer experienceYears,
            String roomNumber
    ) {}

    public record RoleDto(String id, String name, String description, Set<String> permissions) {}
    public record UpdateRolePermissionsRequest(@NotNull Set<String> permissionNames) {}
    public record PermissionDto(String id, String name, String description) {}

    public record DepartmentRequest(@NotBlank @Size(max = 100) String name, String description) {}
    public record DepartmentDto(String id, String name, String description, boolean active) {}

    public record DoctorDto(
            String id,
            String userId,
            String fullName,
            String email,
            String phone,
            String departmentId,
            String departmentName,
            String specialization,
            String licenseNo,
            BigDecimal consultationFee,
            Integer experienceYears,
            String bio,
            String roomNumber
    ) {}

    public record ContactDto(String id, String fullName, String email, Set<String> roles, String label) {}

    public static UserSummary toSummary(User u, String doctorId, String patientId) {
        Set<String> roles = u.getRoles().stream().map(Role::getName).collect(java.util.stream.Collectors.toSet());
        Set<String> perms = u.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(Permission::getName)
                .collect(java.util.stream.Collectors.toSet());
        return new UserSummary(u.getId(), u.getEmail(), u.getFullName(), u.getPhone(),
                u.isActive(), roles, perms, doctorId, patientId, u.getCreatedAt());
    }

    public static DoctorDto toDoctorDto(Doctor d) {
        return new DoctorDto(
                d.getId(),
                d.getUser().getId(),
                d.getUser().getFullName(),
                d.getUser().getEmail(),
                d.getUser().getPhone(),
                d.getDepartment() != null ? d.getDepartment().getId() : null,
                d.getDepartment() != null ? d.getDepartment().getName() : null,
                d.getSpecialization(),
                d.getLicenseNo(),
                d.getConsultationFee(),
                d.getExperienceYears(),
                d.getBio(),
                d.getRoomNumber()
        );
    }
}
