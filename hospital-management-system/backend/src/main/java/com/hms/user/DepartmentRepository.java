package com.hms.user;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DepartmentRepository extends JpaRepository<Department, String> {
    Optional<Department> findByNameIgnoreCase(String name);
    List<Department> findByActiveTrueOrderByNameAsc();
}
