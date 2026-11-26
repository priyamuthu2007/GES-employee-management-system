package com.employeehub.document;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "replaced_document_files")
@Getter
@Setter
@NoArgsConstructor
public class ReplacedDocumentFile {
    public enum CleanupStatus { PENDING, IN_USE, FAILED, DELETED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long documentId;

    @Column(nullable = false)
    private Long employeeId;

    @Column(nullable = false, unique = true)
    private String storageKey;

    @Column(nullable = false)
    private String replacedBy;

    @Column(nullable = false, updatable = false)
    private Instant replacedAt;

    @Column(nullable = false)
    private Instant retainUntil;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CleanupStatus cleanupStatus = CleanupStatus.PENDING;

    private Instant cleanupAttemptedAt;
    private Instant cleanedAt;
    @Column(length = 500)
    private String cleanupError;

    public ReplacedDocumentFile(Long documentId, Long employeeId, String storageKey, String replacedBy,
                                Instant replacedAt, Instant retainUntil) {
        this.documentId = documentId;
        this.employeeId = employeeId;
        this.storageKey = storageKey;
        this.replacedBy = replacedBy;
        this.replacedAt = replacedAt;
        this.retainUntil = retainUntil;
    }
}
