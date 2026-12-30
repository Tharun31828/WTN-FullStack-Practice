package com.hms.user;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DoctorRepository extends JpaRepository<Doctor, String> {
    Optional<Doctor> findByUserId(String userId);
    List<Doctor> findByDepartmentId(String departmentId);

    @Query("SELECT d FROM Doctor d WHERE d.user.deletedAt IS NULL AND d.user.active = true ORDER BY d.user.fullName ASC")
    List<Doctor> findAllActive();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Doctor d WHERE d.id = :id")
    Optional<Doctor> findByIdForUpdate(@Param("id") String id);

    @Query("SELECT COUNT(d) FROM Doctor d WHERE d.user.deletedAt IS NULL AND d.user.active = true")
    long countActive();
}
