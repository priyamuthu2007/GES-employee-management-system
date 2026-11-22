package com.employeehub.dashboard;

import com.employeehub.employee.Employee;
import com.employeehub.employee.EmployeeDocument;
import com.employeehub.employee.EmployeeDocumentRepository;
import com.employeehub.employee.EmployeeRepository;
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
    public DashboardController(EmployeeRepository employees, EmployeeDocumentRepository documents) {
        this.employees = employees; this.documents = documents;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public DashboardView dashboard() {
        List<Employee> allRecently = employees.findTop5ByOrderByUpdatedAtDesc();
        return new DashboardView(
                employees.count(),
                employees.countByStatus(Employee.Status.ACTIVE),
                employees.countByStatus(Employee.Status.INACTIVE),
                (int) employees.countDepartments(),
                employees.findTop5ByOrderByCreatedAtDesc().stream().map(this::employeeSummary).toList(),
                allRecently.stream().map(this::employeeSummary).toList(),
                employees.countByDepartment().stream().map(row -> new DepartmentCount((String) row[0], (Long) row[1])).toList(),
                documents.findExpiring(LocalDate.now(), LocalDate.now().plusDays(30)).stream().map(this::expiring).toList());
    }

    private EmployeeSummary employeeSummary(Employee e) {
        return new EmployeeSummary(e.getId(), e.getEmployeeId(), e.getFullName(), e.getEmail(), e.getDepartment(),
                e.getDesignation(), e.getDateOfJoining(), e.getStatus(),
                e.getProfilePhotoKey() == null ? null : "/employees/" + e.getId() + "/photo");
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
