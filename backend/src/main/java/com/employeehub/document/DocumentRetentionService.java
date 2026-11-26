package com.employeehub.document;

import com.employeehub.employee.ActivityEvent;
import com.employeehub.employee.ActivityEventRepository;
import com.employeehub.employee.EmployeeDocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class DocumentRetentionService {
    private static final Logger log = LoggerFactory.getLogger(DocumentRetentionService.class);
    private static final String SYSTEM_ACTOR = "system:document-retention";

    private final ReplacedDocumentFileRepository replacedFiles;
    private final EmployeeDocumentRepository documents;
    private final ActivityEventRepository activity;
    private final DocumentStorageService storage;
    private final TransactionTemplate transactions;
    private final long retentionDays;
    private final boolean cleanupEnabled;

    public DocumentRetentionService(ReplacedDocumentFileRepository replacedFiles, EmployeeDocumentRepository documents,
                                    ActivityEventRepository activity, DocumentStorageService storage,
                                    TransactionTemplate transactions,
                                    @Value("${app.storage.replacement-retention-days:90}") long retentionDays,
                                    @Value("${app.storage.backup-retention-days:90}") long backupRetentionDays,
                                    @Value("${app.storage.cleanup.enabled:false}") boolean cleanupEnabled) {
        if (retentionDays < 1) throw new IllegalArgumentException("Document retention must be at least one day.");
        if (backupRetentionDays < 1 || retentionDays < backupRetentionDays)
            throw new IllegalArgumentException("Document retention must be at least as long as database backup retention.");
        this.replacedFiles = replacedFiles;
        this.documents = documents;
        this.activity = activity;
        this.storage = storage;
        this.transactions = transactions;
        this.retentionDays = retentionDays;
        this.cleanupEnabled = cleanupEnabled;
    }

    public void recordReplacement(Long documentId, Long employeeId, String storageKey, String actor) {
        Instant replacedAt = Instant.now();
        replacedFiles.save(new ReplacedDocumentFile(documentId, employeeId, storageKey, actor, replacedAt,
                replacedAt.plus(retentionDays, ChronoUnit.DAYS)));
    }

    @Scheduled(cron = "${app.storage.cleanup-cron:0 15 3 * * *}")
    public void scheduledCleanup() {
        if (!cleanupEnabled) return;
        cleanupExpiredFiles();
    }

    public int cleanupExpiredFiles() {
        Instant now = Instant.now();
        List<Long> dueIds = replacedFiles
                .findTop100ByRetainUntilLessThanEqualAndCleanupStatusNotOrderByRetainUntilAsc(
                        now, ReplacedDocumentFile.CleanupStatus.DELETED)
                .stream().map(ReplacedDocumentFile::getId).toList();
        int processed = 0;
        for (Long id : dueIds) {
            transactions.executeWithoutResult(status -> cleanupOne(id, now));
            processed++;
        }
        return processed;
    }

    private void cleanupOne(Long id, Instant now) {
        ReplacedDocumentFile reference = replacedFiles.findByIdForUpdate(id).orElse(null);
        if (reference == null || reference.getCleanupStatus() == ReplacedDocumentFile.CleanupStatus.DELETED
                || reference.getRetainUntil().isAfter(now)) return;

        reference.setCleanupAttemptedAt(now);
        if (documents.existsByStorageKeyAndDeletedFalse(reference.getStorageKey())) {
            reference.setCleanupStatus(ReplacedDocumentFile.CleanupStatus.IN_USE);
            reference.setCleanupError(null);
            replacedFiles.save(reference);
            activity.save(new ActivityEvent(reference.getEmployeeId(), SYSTEM_ACTOR, "DOCUMENT_CLEANUP_SKIPPED",
                    "Retained document file cleanup was skipped because an active document still references it"));
            return;
        }

        try {
            storage.delete(reference.getStorageKey());
            reference.setCleanupStatus(ReplacedDocumentFile.CleanupStatus.DELETED);
            reference.setCleanedAt(now);
            reference.setCleanupError(null);
            replacedFiles.save(reference);
            activity.save(new ActivityEvent(reference.getEmployeeId(), SYSTEM_ACTOR, "DOCUMENT_FILE_CLEANED",
                    "A replaced document file passed its retention period and was removed from private storage"));
        } catch (IOException | SecurityException | IllegalArgumentException exception) {
            reference.setCleanupStatus(ReplacedDocumentFile.CleanupStatus.FAILED);
            reference.setCleanupError(exception.getClass().getSimpleName());
            replacedFiles.save(reference);
            activity.save(new ActivityEvent(reference.getEmployeeId(), SYSTEM_ACTOR, "DOCUMENT_CLEANUP_FAILED",
                    "Cleanup of a replaced document file failed and will be retried"));
            log.warn("Could not clean retained document file reference {}", id, exception);
        }
    }
}
