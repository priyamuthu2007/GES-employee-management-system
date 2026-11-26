package com.employeehub.employee;

import com.employeehub.department.Department;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "employees", indexes = {
        @Index(name = "idx_employee_name", columnList = "full_name"),
        @Index(name = "idx_employee_department", columnList = "department"),
        @Index(name = "idx_employee_email", columnList = "email")
})
@Getter @Setter @NoArgsConstructor
public class Employee {
    public enum Status { ACTIVE, INACTIVE, ON_LEAVE }
    public enum EmploymentType { FULL_TIME, PART_TIME, CONTRACT, INTERN }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true) private String employeeId;
    @Column(name = "full_name", nullable = false) private String fullName;
    @Column(nullable = false, unique = true) private String email;
    private String phone;
    private LocalDate dateOfBirth;
    private String gender;
    @Column(length = 1000) private String address;
    @Column(length = 2000) private String technicalSkills;
    private String profilePhotoKey;
    private String emergencyContactName;
    private String emergencyContactPhone;
    private String department;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department departmentRef;
    private String designation;
    private LocalDate dateOfJoining;
    @Enumerated(EnumType.STRING) private EmploymentType employmentType = EmploymentType.FULL_TIME;
    private String reportingManager;
    private String workLocation;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Status status = Status.ACTIVE;
    private String previousExperience;
    @Column(nullable = false, updatable = false) private Instant createdAt = Instant.now();
    @Column(nullable = false) private Instant updatedAt = Instant.now();
    @BatchSize(size = 32)
    @OneToMany(mappedBy = "employee", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Qualification> qualifications = new ArrayList<>();
    @BatchSize(size = 32)
    @OneToMany(mappedBy = "employee", cascade = CascadeType.ALL)
    private List<EmployeeDocument> documents = new ArrayList<>();
    @BatchSize(size = 32)
    @OneToMany(mappedBy = "employee", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<EmploymentRecord> employmentHistory = new ArrayList<>();

    @PreUpdate void beforeUpdate() { updatedAt = Instant.now(); }
}
