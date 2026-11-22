package com.employeehub.employee;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;

@Entity
@Table(name = "employee_activity", indexes = @Index(name = "idx_activity_employee_time", columnList = "employee_id, occurred_at"))
@Getter @Setter @NoArgsConstructor
public class ActivityEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "employee_id", nullable = false) private Long employeeId;
    @Column(nullable = false) private String actor;
    @Column(nullable = false) private String action;
    @Column(nullable = false, length = 500) private String summary;
    @Column(nullable = false, updatable = false) private Instant occurredAt = Instant.now();

    public ActivityEvent(Long employeeId, String actor, String action, String summary) {
        this.employeeId = employeeId;
        this.actor = actor;
        this.action = action;
        this.summary = summary;
    }
}
