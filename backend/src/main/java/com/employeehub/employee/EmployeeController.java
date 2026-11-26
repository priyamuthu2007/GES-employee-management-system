package com.employeehub.employee;

import com.employeehub.department.Department;
import com.employeehub.department.DepartmentRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import com.employeehub.document.DocumentStorageService;
import java.nio.file.Files;
import java.io.IOException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/employees")
@Transactional
public class EmployeeController {
    private final EmployeeRepository employees;
    private final DepartmentRepository departments;
    private final EmploymentRecordRepository employmentRecords;
    private final ActivityEventRepository activity;
    private final DocumentStorageService storage;
    public EmployeeController(EmployeeRepository employees, DepartmentRepository departments, EmploymentRecordRepository employmentRecords,
                              ActivityEventRepository activity, DocumentStorageService storage) {
        this.employees = employees; this.departments = departments; this.employmentRecords = employmentRecords;
        this.activity = activity; this.storage = storage;
    }

    @GetMapping
    public Page<EmployeeView> search(@RequestParam(defaultValue = "") String q,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "12") int size,
                                     @RequestParam(defaultValue = "fullName,asc") String sort,
                                     @RequestParam(defaultValue = "") String department,
                                     Authentication authentication) {
        if (page < 0 || size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or page size");
        String[] parts = sort.split(",", 2);
        String field = List.of("fullName", "employeeId", "department", "dateOfJoining", "createdAt").contains(parts[0]) ? parts[0] : "fullName";
        Sort.Direction direction = parts.length > 1 && parts[1].equalsIgnoreCase("desc") ? Sort.Direction.DESC : Sort.Direction.ASC;
        boolean privileged = isPrivileged(authentication);
        return employees.search(q.trim(), department.trim(),
                PageRequest.of(page, size, Sort.by(direction, field))).map(e -> view(e, privileged));
    }

    @GetMapping("/{id}")
    public EmployeeView get(@PathVariable Long id, Authentication authentication) { return view(find(id), isPrivileged(authentication)); }

    @GetMapping("/{id}/photo")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public ResponseEntity<Resource> photo(@PathVariable Long id) throws IOException {
        Employee employee = find(id);
        if (employee.getProfilePhotoKey() == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile photograph not found");
        var path = storage.resolve(employee.getProfilePhotoKey());
        if (!Files.exists(path)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile photograph is missing from storage");
        String extension = employee.getProfilePhotoKey().substring(employee.getProfilePhotoKey().lastIndexOf('.') + 1);
        MediaType type = extension.equals("png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type).body(new UrlResource(path.toUri()));
    }

    @PutMapping("/{id}/photo")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public EmployeeView updatePhoto(@PathVariable Long id, @RequestPart("file") MultipartFile file, Authentication authentication) throws IOException {
        Employee employee = find(id);
        DocumentStorageService.StoredFile stored;
        try { stored = storage.storeImage(file); }
        catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage()); }
        employee.setProfilePhotoKey(stored.key());
        Employee saved = employees.save(employee);
        activity.save(new ActivityEvent(id, authentication.getName(), "PHOTO_UPDATED", "Profile photograph was updated"));
        return view(saved, true);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeView create(@Valid @RequestBody EmployeeRequest request, Authentication authentication) {
        if (employees.existsByEmailIgnoreCase(request.email())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Email address is already in use");
        Employee employee = new Employee();
        apply(employee, request);
        if (request.employeeId() != null && !request.employeeId().isBlank()) {
            if (employees.existsByEmployeeIdIgnoreCase(request.employeeId().trim())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Employee ID already exists");
            employee.setEmployeeId(request.employeeId().trim());
        } else {
            employee.setEmployeeId("PENDING-" + java.util.UUID.randomUUID());
        }
        employee.setCreatedAt(Instant.now());
        Employee saved = employees.save(employee);
        if (request.employeeId() == null || request.employeeId().isBlank()) {
            saved.setEmployeeId("EMP-" + String.format("%05d", saved.getId()));
            saved = employees.save(saved);
        }
        activity.save(new ActivityEvent(saved.getId(), authentication.getName(), "EMPLOYEE_CREATED", "Employee profile was created"));
        return view(saved, true);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public EmployeeView update(@PathVariable Long id, @Valid @RequestBody EmployeeRequest request, Authentication authentication) {
        Employee employee = find(id);
        if (!employee.getEmail().equalsIgnoreCase(request.email()) && employees.existsByEmailIgnoreCaseAndIdNot(request.email(), id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email address is already in use");
        if (request.employeeId() != null && !request.employeeId().isBlank()
                && !employee.getEmployeeId().equalsIgnoreCase(request.employeeId())
                && employees.existsByEmployeeIdIgnoreCase(request.employeeId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Employee ID already exists");
        apply(employee, request);
        Employee saved = employees.save(employee);
        activity.save(new ActivityEvent(id, authentication.getName(), "PROFILE_UPDATED", "Employee profile was updated"));
        return view(saved, true);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public EmployeeView deactivate(@PathVariable Long id, Authentication authentication) {
        Employee employee = find(id);
        employee.setStatus(Employee.Status.INACTIVE);
        Employee saved = employees.save(employee);
        activity.save(new ActivityEvent(id, authentication.getName(), "EMPLOYEE_DEACTIVATED", "Employee was deactivated"));
        return view(saved, true);
    }

    @PutMapping("/{id}/activation")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public EmployeeView setActivation(@PathVariable Long id, @RequestParam Employee.Status status, Authentication authentication) {
        if (status != Employee.Status.ACTIVE && status != Employee.Status.INACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only ACTIVE or INACTIVE activation states are supported");
        }
        Employee employee = find(id);
        employee.setStatus(status);
        Employee saved = employees.save(employee);
        activity.save(new ActivityEvent(id, authentication.getName(),
                status == Employee.Status.ACTIVE ? "EMPLOYEE_REACTIVATED" : "EMPLOYEE_DEACTIVATED",
                status == Employee.Status.ACTIVE ? "Employee was reactivated" : "Employee was deactivated"));
        return view(saved, true);
    }

    @PostMapping("/{id}/qualifications")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeView addQualification(@PathVariable Long id, @Valid @RequestBody QualificationRequest request, Authentication authentication) {
        Employee employee = find(id);
        Qualification qualification = new Qualification();
        qualification.setEmployee(employee);
        apply(qualification, request);
        employee.getQualifications().add(qualification);
        Employee saved = employees.save(employee);
        activity.save(new ActivityEvent(id, authentication.getName(), "QUALIFICATION_ADDED", "An education qualification was added"));
        return view(saved, true);
    }

    @PutMapping("/{id}/qualifications/{qualificationId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public EmployeeView updateQualification(@PathVariable Long id, @PathVariable Long qualificationId,
                                             @Valid @RequestBody QualificationRequest request,
                                             Authentication authentication) {
        Employee employee = find(id);
        Qualification qualification = employee.getQualifications().stream()
                .filter(item -> item.getId().equals(qualificationId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Qualification not found for this employee"));
        apply(qualification, request);
        Employee saved = employees.save(employee);
        activity.save(new ActivityEvent(id, authentication.getName(), "QUALIFICATION_UPDATED", "An education qualification was updated"));
        return view(saved, true);
    }

    @PostMapping("/{id}/employment-history")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeView addEmploymentRecord(@PathVariable Long id, @Valid @RequestBody EmploymentRequest request,
                                             Authentication authentication) {
        if (request.endDate() != null && request.endDate().isBefore(request.startDate()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date cannot be before start date");
        Employee employee = find(id);
        EmploymentRecord record = new EmploymentRecord();
        record.setEmployee(employee);
        record.setDesignation(request.designation().trim());
        record.setDepartment(request.department());
        record.setStartDate(request.startDate());
        record.setEndDate(request.endDate());
        record.setNotes(request.notes());
        employee.getEmploymentHistory().add(record);
        Employee saved = employees.save(employee);
        activity.save(new ActivityEvent(id, authentication.getName(), "EMPLOYMENT_HISTORY_ADDED", "Employment history record was added"));
        return view(saved, true);
    }

    @PutMapping("/{id}/employment-history/{recordId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public EmployeeView updateEmploymentRecord(@PathVariable Long id, @PathVariable Long recordId,
                                                @Valid @RequestBody EmploymentRequest request,
                                                Authentication authentication) {
        if (request.endDate() != null && request.endDate().isBefore(request.startDate()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date cannot be before start date");
        find(id);
        EmploymentRecord record = employmentRecords.findByIdAndEmployeeId(recordId, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Employment record not found for this employee"));
        record.setDesignation(request.designation().trim());
        record.setDepartment(request.department());
        record.setStartDate(request.startDate());
        record.setEndDate(request.endDate());
        record.setNotes(request.notes());
        employmentRecords.save(record);
        Employee employee = find(id);
        activity.save(new ActivityEvent(id, authentication.getName(), "EMPLOYMENT_HISTORY_UPDATED", "An employment history record was updated"));
        return view(employee, true);
    }

    @GetMapping("/{id}/activity")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public List<ActivityView> activity(@PathVariable Long id) {
        find(id);
        return activity.findTop20ByEmployeeIdOrderByOccurredAtDesc(id).stream()
                .map(event -> new ActivityView(event.getId(), event.getActor(), event.getAction(), event.getSummary(), event.getOccurredAt())).toList();
    }

    private Employee find(Long id) {
        return employees.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee not found"));
    }

    private void apply(Employee e, EmployeeRequest r) {
        if (r.employeeId() != null && !r.employeeId().isBlank()) e.setEmployeeId(r.employeeId().trim());
        e.setFullName(r.fullName().trim());
        e.setEmail(r.email().trim().toLowerCase());
        e.setPhone(r.phone());
        e.setDateOfBirth(r.dateOfBirth());
        e.setGender(r.gender());
        e.setAddress(r.address());
        e.setTechnicalSkills(r.technicalSkills());
        e.setEmergencyContactName(r.emergencyContactName());
        e.setEmergencyContactPhone(r.emergencyContactPhone());
        String departmentName = r.department() == null ? null : r.department().trim();
        if (departmentName == null || departmentName.isEmpty()) {
            e.setDepartment(null);
            e.setDepartmentRef(null);
        } else {
            Department department = departments.findByNameIgnoreCaseAndActiveTrue(departmentName)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select an active department"));
            e.setDepartment(department.getName());
            e.setDepartmentRef(department);
        }
        e.setDesignation(r.designation());
        e.setDateOfJoining(r.dateOfJoining());
        e.setEmploymentType(r.employmentType() == null ? Employee.EmploymentType.FULL_TIME : r.employmentType());
        e.setReportingManager(r.reportingManager());
        e.setWorkLocation(r.workLocation());
        e.setStatus(r.status() == null ? Employee.Status.ACTIVE : r.status());
        e.setPreviousExperience(r.previousExperience());
    }

    private void apply(Qualification qualification, QualificationRequest request) {
        qualification.setQualification(request.qualification().trim());
        qualification.setInstitution(request.institution());
        qualification.setUniversity(request.university());
        qualification.setGraduationYear(request.graduationYear());
        qualification.setGrade(request.grade());
    }

    private boolean isPrivileged(Authentication authentication) {
        return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .anyMatch(role -> role.equals("ROLE_SUPER_ADMIN") || role.equals("ROLE_HR_ADMIN"));
    }

    private EmployeeView view(Employee e, boolean privileged) {
        return new EmployeeView(e.getId(), e.getEmployeeId(), e.getFullName(), e.getEmail(), privileged ? e.getPhone() : null,
                privileged ? e.getDateOfBirth() : null, privileged ? e.getGender() : null, privileged ? e.getAddress() : null,
                privileged ? e.getEmergencyContactName() : null, privileged ? e.getEmergencyContactPhone() : null,
                e.getDepartment(), e.getDesignation(), e.getDateOfJoining(), e.getEmploymentType(), e.getReportingManager(),
                e.getWorkLocation(), e.getStatus(), privileged ? e.getPreviousExperience() : null, e.getTechnicalSkills(),
                !privileged || e.getProfilePhotoKey() == null ? null : "/employees/" + e.getId() + "/photo",
                e.getCreatedAt(), e.getUpdatedAt(),
                e.getQualifications().stream().map(q -> new QualificationView(q.getId(), q.getQualification(), q.getInstitution(),
                        q.getUniversity(), q.getGraduationYear(), q.getGrade())).toList(),
                e.getDocuments().stream().filter(d -> !d.isDeleted() && (privileged
                        || (d.isViewerDownloadAllowed() && d.getVerificationStatus() == EmployeeDocument.VerificationStatus.VERIFIED)))
                        .map(d -> new DocumentView(d.getId(), d.getName(), d.getCategory(), d.getIssuingOrganization(),
                        d.getIssueDate(), d.getExpiryDate(), d.getFileType(), d.getUploadedAt(), d.getVerificationStatus(),
                        d.getUploadedBy(), d.isViewerDownloadAllowed(),
                        d.getQualification() == null ? null : d.getQualification().getId())).toList(),
                e.getEmploymentHistory().stream().map(record -> new EmploymentView(record.getId(), record.getDesignation(),
                        record.getDepartment(), record.getStartDate(), record.getEndDate(),
                        privileged ? record.getNotes() : null)).toList());
    }

    public record EmployeeRequest(@NotBlank String fullName, String employeeId, @NotBlank @Email String email, String phone,
            LocalDate dateOfBirth, String gender, String address, String emergencyContactName, String emergencyContactPhone,
            String department, String designation, LocalDate dateOfJoining, Employee.EmploymentType employmentType,
            String reportingManager, String workLocation, Employee.Status status, String previousExperience, String technicalSkills) {}
    public record QualificationRequest(@NotBlank @Size(max = 255) String qualification, String institution, String university,
            @Min(1900) @Max(2100) Integer graduationYear, @Size(max = 255) String grade) {}
    public record EmploymentRequest(@NotBlank @Size(max = 255) String designation, String department, @jakarta.validation.constraints.NotNull LocalDate startDate,
            LocalDate endDate, String notes) {}
    public record QualificationView(Long id, String qualification, String institution, String university, Integer graduationYear, String grade) {}
    public record DocumentView(Long id, String name, EmployeeDocument.Category category, String issuingOrganization,
            LocalDate issueDate, LocalDate expiryDate, String fileType, Instant uploadedAt,
            EmployeeDocument.VerificationStatus verificationStatus, String uploadedBy, boolean viewerDownloadAllowed, Long qualificationId) {}
    public record ActivityView(Long id, String actor, String action, String summary, Instant occurredAt) {}
    public record EmploymentView(Long id, String designation, String department, LocalDate startDate, LocalDate endDate, String notes) {}
    public record EmployeeView(Long id, String employeeId, String fullName, String email, String phone, LocalDate dateOfBirth,
            String gender, String address, String emergencyContactName, String emergencyContactPhone, String department,
            String designation, LocalDate dateOfJoining, Employee.EmploymentType employmentType, String reportingManager,
            String workLocation, Employee.Status status, String previousExperience, String technicalSkills, String photoUrl, Instant createdAt, Instant updatedAt,
            List<QualificationView> qualifications, List<DocumentView> documents, List<EmploymentView> employmentHistory) {}
}
