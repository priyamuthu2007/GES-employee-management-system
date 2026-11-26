package com.employeehub.dashboard;

import com.employeehub.department.DepartmentRepository;
import com.employeehub.employee.Employee;
import com.employeehub.employee.EmployeeDocument;
import com.employeehub.employee.EmployeeDocumentRepository;
import com.employeehub.employee.EmployeeRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final EmployeeRepository employees;
    private final EmployeeDocumentRepository documents;
    private final DepartmentRepository departments;
    public DashboardController(EmployeeRepository employees, EmployeeDocumentRepository documents, DepartmentRepository departments) {
        this.employees = employees; this.documents = documents; this.departments = departments;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public DashboardView dashboard(Authentication authentication) {
        boolean privileged = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(role -> role.equals("ROLE_SUPER_ADMIN") || role.equals("ROLE_HR_ADMIN"));
        List<Employee> allRecently = employees.findTop5ByOrderByUpdatedAtDesc();
        return new DashboardView(
                employees.count(),
                employees.countByStatus(Employee.Status.ACTIVE),
                employees.countByStatus(Employee.Status.INACTIVE),
                (int) departments.count(),
                employees.findTop5ByOrderByCreatedAtDesc().stream().map(e -> employeeSummary(e, privileged)).toList(),
                allRecently.stream().map(e -> employeeSummary(e, privileged)).toList(),
                employees.countByDepartment().stream().map(row -> new DepartmentCount((String) row[0], (Long) row[1])).toList(),
                documents.findExpiring(LocalDate.now(), LocalDate.now().plusDays(30)).stream()
                        .filter(document -> privileged || (document.isViewerDownloadAllowed()
                                && document.getVerificationStatus() == EmployeeDocument.VerificationStatus.VERIFIED))
                        .map(this::expiring).toList());
    }

    private EmployeeSummary employeeSummary(Employee e, boolean privileged) {
        return new EmployeeSummary(e.getId(), e.getEmployeeId(), e.getFullName(), e.getEmail(), e.getDepartment(),
                e.getDesignation(), e.getDateOfJoining(), e.getStatus(),
                !privileged || e.getProfilePhotoKey() == null ? null : "/employees/" + e.getId() + "/photo");
    }
    private ExpiringDocument expiring(EmployeeDocument d) {
        return new ExpiringDocument(d.getId(), d.getName(), d.getExpiryDate(), d.getEmployee().getFullName());
    }
    public record DepartmentCount(String department, Long count) {}
    public record EmployeeSummary(Long id, String employeeId, String fullName, String email, String department,
            String designation, LocalDate dateOfJoining, Employee.Status status, String photoUrl) {}
    public record ExpiringDocument(Long id, String name, LocalDate expiryDate, String employeeName) {}
    public record DashboardView(long totalEmployees, long activeEmployees, long inactiveEmployees, int departmentCount,
            List<EmployeeSummary> recentEmployees, List<EmployeeSummary> recentlyUpdated,
            List<DepartmentCount> departments, List<ExpiringDocument> expiringDocuments) {}
}
