package com.hms.user;

import com.hms.appointment.DoctorSchedule;
import com.hms.appointment.DoctorScheduleRepository;
import com.hms.common.ApiException;
import com.hms.common.AuditService;
import com.hms.common.PageResponse;
import com.hms.patient.Patient;
import com.hms.patient.PatientRepository;
import com.hms.user.UserDtos.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;
    private final DoctorScheduleRepository scheduleRepository;
    private final PatientRepository patientRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final AuditService auditService;

    public PageResponse<UserSummary> listUsers(String role, String search, int page, int size) {
        var pg = userRepository.searchUsers(role, search, PageRequest.of(page, Math.min(size, 100), Sort.by("createdAt").descending()));
        return PageResponse.from(pg.map(authService::buildSummary));
    }

    public UserSummary getUser(String id) {
        User u = userRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> ApiException.notFound("User not found."));
        return authService.buildSummary(u);
    }

    @Transactional
    public UserSummary createUser(CreateUserRequest req) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("Email already registered.");
        }
        Set<Role> roles = resolveRoles(req.roles());
        User user = userRepository.save(User.builder()
                .fullName(req.fullName().trim())
                .email(email)
                .phone(req.phone())
                .passwordHash(passwordEncoder.encode(req.password()))
                .roles(roles)
                .active(true)
                .build());

        if (roles.stream().anyMatch(r -> "DOCTOR".equals(r.getName()))) {
            Department dept = StringUtils.hasText(req.departmentId())
                    ? departmentRepository.findById(req.departmentId()).orElse(null) : null;
            Doctor doc = doctorRepository.save(Doctor.builder()
                    .user(user)
                    .department(dept)
                    .specialization(req.specialization() != null ? req.specialization() : "General Physician")
                    .licenseNo(StringUtils.hasText(req.licenseNo()) ? req.licenseNo() : "LIC-" + System.currentTimeMillis() % 100000)
                    .consultationFee(req.consultationFee() != null ? req.consultationFee() : new BigDecimal("600.00"))
                    .experienceYears(req.experienceYears() != null ? req.experienceYears() : 1)
                    .roomNumber(req.roomNumber())
                    .build());
            // Provision default Mon-Sat schedule 09:00-17:00
            for (DayOfWeek day : List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)) {
                scheduleRepository.save(DoctorSchedule.builder()
                        .doctor(doc)
                        .dayOfWeek(day)
                        .startTime(LocalTime.of(9, 0))
                        .endTime(day == DayOfWeek.SATURDAY ? LocalTime.of(13, 0) : LocalTime.of(17, 0))
                        .slotDurationMinutes(30)
                        .active(true)
                        .build());
            }
        }

        if (roles.stream().anyMatch(r -> "PATIENT".equals(r.getName()))) {
            String[] parts = req.fullName().trim().split("\\s+", 2);
            patientRepository.save(Patient.builder()
                    .mrn(authService.generateMrn())
                    .user(user)
                    .firstName(parts[0])
                    .lastName(parts.length > 1 ? parts[1] : parts[0])
                    .dateOfBirth(req.dateOfBirth())
                    .gender(req.gender())
                    .bloodGroup(req.bloodGroup())
                    .email(email)
                    .phone(req.phone())
                    .consentGiven(true)
                    .build());
        }

        auditService.record("CREATE_USER", "USER", user.getId(), "Created user " + email + " with roles " + req.roles());
        return authService.buildSummary(user);
    }

    @Transactional
    public UserSummary updateUser(String id, UpdateUserRequest req) {
        User user = userRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> ApiException.notFound("User not found."));
        user.setFullName(req.fullName().trim());
        user.setPhone(req.phone());
        if (req.active() != null) {
            user.setActive(req.active());
            if (!req.active()) refreshTokenRepository.revokeAllByUserId(user.getId());
        }
        if (StringUtils.hasText(req.newPassword())) {
            if (req.newPassword().length() < 6) {
                throw ApiException.badRequest("Password must be at least 6 characters.");
            }
            user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        }
        if (req.roles() != null && !req.roles().isEmpty()) {
            user.setRoles(resolveRoles(req.roles()));
        }
        userRepository.save(user);

        doctorRepository.findByUserId(user.getId()).ifPresent(doc -> {
            if (StringUtils.hasText(req.departmentId())) {
                departmentRepository.findById(req.departmentId()).ifPresent(doc::setDepartment);
            }
            if (req.specialization() != null) doc.setSpecialization(req.specialization());
            if (req.licenseNo() != null) doc.setLicenseNo(req.licenseNo());
            if (req.consultationFee() != null) doc.setConsultationFee(req.consultationFee());
            if (req.experienceYears() != null) doc.setExperienceYears(req.experienceYears());
            if (req.roomNumber() != null) doc.setRoomNumber(req.roomNumber());
            doctorRepository.save(doc);
        });

        auditService.record("UPDATE_USER", "USER", user.getId(), "Updated user " + user.getEmail());
        return authService.buildSummary(user);
    }

    @Transactional
    public void deleteUser(String id) {
        User user = userRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> ApiException.notFound("User not found."));
        user.setActive(false);
        user.setDeletedAt(Instant.now());
        userRepository.save(user);
        refreshTokenRepository.revokeAllByUserId(user.getId());
        auditService.record("DELETE_USER", "USER", user.getId(), "Soft-deleted user " + user.getEmail());
    }

    public List<RoleDto> listRoles() {
        return roleRepository.findAll().stream()
                .sorted(Comparator.comparing(Role::getName))
                .map(r -> new RoleDto(r.getId(), r.getName(), r.getDescription(),
                        r.getPermissions().stream().map(Permission::getName).collect(Collectors.toCollection(TreeSet::new))))
                .toList();
    }

    public List<PermissionDto> listPermissions() {
        return permissionRepository.findAll().stream()
                .sorted(Comparator.comparing(Permission::getName))
                .map(p -> new PermissionDto(p.getId(), p.getName(), p.getDescription()))
                .toList();
    }

    @Transactional
    public RoleDto updateRolePermissions(String roleId, UpdateRolePermissionsRequest req) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> ApiException.notFound("Role not found."));
        Set<Permission> perms = new HashSet<>();
        for (String name : req.permissionNames()) {
            Permission p = permissionRepository.findByName(name)
                    .orElseThrow(() -> ApiException.badRequest("Unknown permission: " + name));
            perms.add(p);
        }
        role.setPermissions(perms);
        roleRepository.save(role);
        auditService.record("UPDATE_ROLE_PERMS", "ROLE", role.getId(), "Updated permissions for " + role.getName());
        return new RoleDto(role.getId(), role.getName(), role.getDescription(),
                perms.stream().map(Permission::getName).collect(Collectors.toCollection(TreeSet::new)));
    }

    public List<DepartmentDto> listDepartments() {
        return departmentRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(d -> new DepartmentDto(d.getId(), d.getName(), d.getDescription(), d.isActive()))
                .toList();
    }

    @Transactional
    public DepartmentDto createDepartment(DepartmentRequest req) {
        if (departmentRepository.findByNameIgnoreCase(req.name().trim()).isPresent()) {
            throw ApiException.conflict("Department already exists.");
        }
        Department d = departmentRepository.save(Department.builder()
                .name(req.name().trim())
                .description(req.description())
                .active(true)
                .build());
        return new DepartmentDto(d.getId(), d.getName(), d.getDescription(), d.isActive());
    }

    public List<DoctorDto> listDoctors(String departmentId) {
        List<Doctor> docs = StringUtils.hasText(departmentId)
                ? doctorRepository.findByDepartmentId(departmentId).stream()
                    .filter(d -> d.getUser().isActive() && d.getUser().getDeletedAt() == null).toList()
                : doctorRepository.findAllActive();
        return docs.stream().map(UserDtos::toDoctorDto).toList();
    }

    public List<ContactDto> listChatContacts(boolean staffOnly) {
        List<String> roles = staffOnly
                ? List.of("ADMIN", "DOCTOR", "NURSE", "RECEPTIONIST", "PHARMACIST", "LAB_TECH")
                : List.of("ADMIN", "DOCTOR", "NURSE", "RECEPTIONIST", "PHARMACIST", "LAB_TECH", "PATIENT");
        return userRepository.findActiveByRoleNames(roles).stream()
                .sorted(Comparator.comparing(User::getFullName))
                .map(u -> {
                    Set<String> rnames = u.getRoles().stream().map(Role::getName).collect(Collectors.toSet());
                    String label = doctorRepository.findByUserId(u.getId())
                            .map(d -> d.getSpecialization() + (d.getDepartment() != null ? " • " + d.getDepartment().getName() : ""))
                            .orElse(String.join(", ", rnames));
                    return new ContactDto(u.getId(), u.getFullName(), u.getEmail(), rnames, label);
                })
                .toList();
    }

    private Set<Role> resolveRoles(Set<String> names) {
        Set<Role> roles = new HashSet<>();
        for (String name : names) {
            Role r = roleRepository.findByName(name.trim().toUpperCase())
                    .orElseThrow(() -> ApiException.badRequest("Unknown role: " + name));
            roles.add(r);
        }
        return roles;
    }
}
