package com.employeehub.document;

import com.employeehub.employee.Employee;
import com.employeehub.employee.EmployeeController;
import com.employeehub.employee.EmployeeDocument;
import com.employeehub.employee.EmployeeDocumentRepository;
import com.employeehub.employee.EmployeeRepository;
import com.employeehub.employee.Qualification;
import com.employeehub.employee.QualificationRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;

@RestController
@RequestMapping("/api")
@Transactional
public class DocumentController {
    private final EmployeeRepository employees;
    private final EmployeeDocumentRepository documents;
    private final DocumentStorageService storage;
    private final DocumentRetentionService retention;
    private final com.employeehub.employee.ActivityEventRepository activity;
    private final QualificationRepository qualifications;
    public DocumentController(EmployeeRepository employees, EmployeeDocumentRepository documents, DocumentStorageService storage,
                              DocumentRetentionService retention,
                              com.employeehub.employee.ActivityEventRepository activity, QualificationRepository qualifications) {
        this.employees = employees; this.documents = documents; this.storage = storage; this.retention = retention; this.activity = activity;
        this.qualifications = qualifications;
    }

    @PostMapping("/employees/{employeeId}/documents")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeController.DocumentView upload(@PathVariable Long employeeId, @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String name, @RequestParam(defaultValue = "OTHER") EmployeeDocument.Category category,
            @RequestParam(required = false) String issuingOrganization, @RequestParam(required = false) LocalDate issueDate,
            @RequestParam(required = false) LocalDate expiryDate, @RequestParam(required = false) Long qualificationId,
            Authentication authentication) throws IOException {
        Employee employee = employees.findById(employeeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee not found"));
        Qualification qualification = validateQualification(employeeId, qualificationId);
        if (expiryDate != null && issueDate != null && expiryDate.isBefore(issueDate))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiry date cannot be before issue date");
        DocumentStorageService.StoredFile stored;
        try { stored = storage.store(file); }
        catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage()); }
        EmployeeDocument document = new EmployeeDocument();
        document.setEmployee(employee);
        document.setName(name == null || name.isBlank() ? file.getOriginalFilename() : name.trim());
        document.setCategory(category);
        document.setIssuingOrganization(issuingOrganization);
        document.setIssueDate(issueDate);
        document.setExpiryDate(expiryDate);
        document.setQualification(qualification);
        document.setFileType(stored.extension());
        document.setStorageKey(stored.key());
        document.setUploadedBy(authentication.getName());
        EmployeeDocument saved = documents.save(document);
        activity.save(new com.employeehub.employee.ActivityEvent(employeeId, authentication.getName(), "DOCUMENT_UPLOADED", "A document was uploaded: " + saved.getName()));
        return view(saved);
    }

    @GetMapping("/documents/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id, Authentication authentication) throws IOException {
        EmployeeDocument document = find(id);
        boolean privileged = hasRole(authentication, "SUPER_ADMIN") || hasRole(authentication, "HR_ADMIN");
        if (!privileged && (!document.isViewerDownloadAllowed()
                || document.getVerificationStatus() != EmployeeDocument.VerificationStatus.VERIFIED))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Document download has not been authorized");
        var path = storage.resolve(document.getStorageKey());
        if (!Files.exists(path)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document file is missing from storage");
        Resource resource = new UrlResource(path.toUri());
        MediaType type = document.getFileType().equals("pdf") ? MediaType.APPLICATION_PDF :
                document.getFileType().equals("png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type).header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(document.getName()).build().toString()).body(resource);
    }

    @PutMapping("/documents/{id}/replace")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public EmployeeController.DocumentView replace(@PathVariable Long id, @RequestPart("file") MultipartFile file, Authentication authentication) throws IOException {
        EmployeeDocument document = find(id);
        DocumentStorageService.StoredFile stored;
        try { stored = storage.store(file); }
        catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage()); }
        retention.recordReplacement(document.getId(), document.getEmployee().getId(), document.getStorageKey(), authentication.getName());
        document.setStorageKey(stored.key());
        document.setFileType(stored.extension());
        document.setName(file.getOriginalFilename());
        document.setVerificationStatus(EmployeeDocument.VerificationStatus.PENDING);
        document.setViewerDownloadAllowed(false);
        EmployeeDocument saved = documents.save(document);
        activity.save(new com.employeehub.employee.ActivityEvent(document.getEmployee().getId(), authentication.getName(), "DOCUMENT_REPLACED", "An employee document was replaced"));
        return view(saved);
    }

    @PutMapping("/documents/{id}/metadata")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public EmployeeController.DocumentView updateMetadata(@PathVariable Long id, @Valid @RequestBody DocumentMetadataRequest request,
                                                          Authentication authentication) {
        EmployeeDocument document = find(id);
        Qualification qualification = validateQualification(document.getEmployee().getId(), request.qualificationId());
        if (request.issueDate() != null && request.expiryDate() != null && request.expiryDate().isBefore(request.issueDate()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiry date cannot be before issue date");
        document.setName(request.name().trim());
        document.setCategory(request.category());
        document.setIssuingOrganization(request.issuingOrganization());
        document.setIssueDate(request.issueDate());
        document.setExpiryDate(request.expiryDate());
        document.setQualification(qualification);
        EmployeeDocument saved = documents.save(document);
        activity.save(new com.employeehub.employee.ActivityEvent(document.getEmployee().getId(), authentication.getName(),
                "DOCUMENT_UPDATED", "Certificate metadata was updated"));
        return view(saved);
    }

    @PutMapping("/documents/{id}/verification")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public EmployeeController.DocumentView verify(@PathVariable Long id, @RequestParam EmployeeDocument.VerificationStatus status,
            @RequestParam(defaultValue = "false") boolean viewerDownloadAllowed, Authentication authentication) {
        EmployeeDocument document = find(id);
        document.setVerificationStatus(status);
        document.setViewerDownloadAllowed(viewerDownloadAllowed);
        EmployeeDocument saved = documents.save(document);
        activity.save(new com.employeehub.employee.ActivityEvent(document.getEmployee().getId(), authentication.getName(), "DOCUMENT_VERIFIED", "Document status was changed to " + status));
        return view(saved);
    }

    @DeleteMapping("/documents/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication authentication) {
        EmployeeDocument document = find(id);
        document.setDeleted(true);
        document.setDeletedAt(java.time.Instant.now());
        document.setDeletedBy(authentication.getName());
        document.setViewerDownloadAllowed(false);
        documents.save(document);
        activity.save(new com.employeehub.employee.ActivityEvent(document.getEmployee().getId(), authentication.getName(), "DOCUMENT_RETAINED", "Document was removed from the active profile and retained"));
    }

    private EmployeeDocument find(Long id) {
        return documents.findByIdAndDeletedFalse(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
    }
    private Qualification validateQualification(Long employeeId, Long qualificationId) {
        if (qualificationId == null) return null;
        Qualification qualification = qualifications.findById(qualificationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Qualification not found"));
        if (!qualification.getEmployee().getId().equals(employeeId))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Qualification does not belong to this employee");
        return qualification;
    }
    private boolean hasRole(Authentication auth, String role) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }
    private EmployeeController.DocumentView view(EmployeeDocument d) {
        return new EmployeeController.DocumentView(d.getId(), d.getName(), d.getCategory(), d.getIssuingOrganization(), d.getIssueDate(),
                d.getExpiryDate(), d.getFileType(), d.getUploadedAt(), d.getVerificationStatus(), d.getUploadedBy(),
                d.isViewerDownloadAllowed(), d.getQualification() == null ? null : d.getQualification().getId());
    }

    public record DocumentMetadataRequest(@jakarta.validation.constraints.NotBlank String name,
                                          EmployeeDocument.Category category, String issuingOrganization,
                                          LocalDate issueDate, LocalDate expiryDate, Long qualificationId) {}
}
