package com.employeehub.document;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ReplacedDocumentFileRepository extends JpaRepository<ReplacedDocumentFile, Long> {
    List<ReplacedDocumentFile> findTop100ByRetainUntilLessThanEqualAndCleanupStatusNotOrderByRetainUntilAsc(
            Instant now, ReplacedDocumentFile.CleanupStatus cleanupStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from ReplacedDocumentFile f where f.id = :id")
    Optional<ReplacedDocumentFile> findByIdForUpdate(@Param("id") Long id);
}
