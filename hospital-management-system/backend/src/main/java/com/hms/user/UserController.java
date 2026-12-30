package com.hms.user;

import com.hms.common.AuditLog;
import com.hms.common.AuditLogRepository;
import com.hms.common.PageResponse;
import com.hms.security.SecurityUtils;
import com.hms.user.UserDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;
    private final AuditLogRepository auditLogRepository;

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<UserSummary> listUsers(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return userService.listUsers(role, search, page, size);
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserSummary getUser(@PathVariable String id) {
        return userService.getUser(id);
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserSummary> createUser(@Valid @RequestBody CreateUserRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createUser(req));
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserSummary updateUser(@PathVariable String id, @Valid @RequestBody UpdateUserRequest req) {
        return userService.updateUser(id, req);
    }

    @DeleteMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> deleteUser(@PathVariable String id) {
        userService.deleteUser(id);
        return Map.of("message", "User deactivated successfully.");
    }

    @GetMapping("/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public List<RoleDto> listRoles() {
        return userService.listRoles();
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasRole('ADMIN')")
    public List<PermissionDto> listPermissions() {
        return userService.listPermissions();
    }

    @PutMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasRole('ADMIN')")
    public RoleDto updateRolePermissions(@PathVariable String roleId, @Valid @RequestBody UpdateRolePermissionsRequest req) {
        return userService.updateRolePermissions(roleId, req);
    }

    @GetMapping("/departments")
    public List<DepartmentDto> listDepartments() {
        return userService.listDepartments();
    }

    @PostMapping("/departments")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DepartmentDto> createDepartment(@Valid @RequestBody DepartmentRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createDepartment(req));
    }

    @GetMapping("/doctors")
    public List<DoctorDto> listDoctors(@RequestParam(required = false) String departmentId) {
        return userService.listDoctors(departmentId);
    }

    @GetMapping("/contacts")
    public List<ContactDto> listContacts() {
        boolean isPatientOnly = SecurityUtils.currentUser().hasRole("PATIENT")
                && SecurityUtils.currentUser().getRoleNames().size() == 1;
        return userService.listChatContacts(isPatientOnly);
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<AuditLog> auditLogs(@RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "30") int size) {
        return PageResponse.from(auditLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, Math.min(size, 100))));
    }
}
