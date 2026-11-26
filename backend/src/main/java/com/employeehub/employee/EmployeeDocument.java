package com.employeehub.employee;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "employee_documents")
@BatchSize(size = 32)
@Getter @Setter @NoArgsConstructor
public class EmployeeDocument {
    public enum VerificationStatus { PENDING, VERIFIED, REJECTED }
    public enum Category { TENTH_CERTIFICATE, TWELFTH_CERTIFICATE, UNDERGRADUATE, POSTGRADUATE, TECHNICAL, PROFESSIONAL, EXPERIENCE_LETTER, TRAINING, IDENTITY, OTHER }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(nullable = false)
    private Employee employee;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "qualification_id")
    private Qualification qualification;
    @Column(nullable = false) private String name;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Category category = Category.OTHER;
    private String issuingOrganization;
    private LocalDate issueDate;
    private LocalDate expiryDate;
    @Column(nullable = false) private String fileType;
    @Column(nullable = false) private String storageKey;
    @Column(nullable = false) private String uploadedBy;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private VerificationStatus verificationStatus = VerificationStatus.PENDING;
    @Column(nullable = false) private boolean viewerDownloadAllowed = false;
    @Column(nullable = false) private boolean deleted = false;
    private java.time.Instant deletedAt;
    private String deletedBy;
    @Column(nullable = false, updatable = false) private Instant uploadedAt = Instant.now();
}
