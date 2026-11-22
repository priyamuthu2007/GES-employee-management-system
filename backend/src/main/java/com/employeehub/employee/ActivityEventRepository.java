package com.employeehub.employee;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ActivityEventRepository extends JpaRepository<ActivityEvent, Long> {
    List<ActivityEvent> findTop20ByEmployeeIdOrderByOccurredAtDesc(Long employeeId);
}
