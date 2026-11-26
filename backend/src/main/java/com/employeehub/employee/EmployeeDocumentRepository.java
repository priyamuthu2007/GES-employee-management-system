package com.employeehub.employee;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.List;

public interface EmployeeDocumentRepository extends JpaRepository<EmployeeDocument, Long> {
    Optional<EmployeeDocument> findByIdAndEmployeeId(Long id, Long employeeId);
    Optional<EmployeeDocument> findByIdAndDeletedFalse(Long id);
    boolean existsByStorageKeyAndDeletedFalse(String storageKey);
    List<EmployeeDocument> findByEmployeeIdAndDeletedFalseOrderByUploadedAtDesc(Long employeeId);
    List<EmployeeDocument> findByQualificationIdAndDeletedFalseOrderByUploadedAtDesc(Long qualificationId);
    @Query("select d from EmployeeDocument d where d.deleted = false and d.expiryDate between :from and :to order by d.expiryDate")
    List<EmployeeDocument> findExpiring(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
