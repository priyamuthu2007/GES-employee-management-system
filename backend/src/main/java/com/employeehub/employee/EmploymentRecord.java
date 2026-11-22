package com.employeehub.employee;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "employment_history")
@Getter @Setter @NoArgsConstructor
public class EmploymentRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(nullable = false)
    private Employee employee;
    @Column(nullable = false) private String designation;
    private String department;
    @Column(nullable = false) private LocalDate startDate;
    private LocalDate endDate;
    @Column(length = 1000) private String notes;
}
