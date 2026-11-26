package com.employeehub.employee;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmploymentRecordRepository extends JpaRepository<EmploymentRecord, Long> {
    Optional<EmploymentRecord> findByIdAndEmployeeId(Long id, Long employeeId);
}
