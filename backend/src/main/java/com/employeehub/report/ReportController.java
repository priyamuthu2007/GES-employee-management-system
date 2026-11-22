package com.employeehub.report;

import com.employeehub.employee.Employee;
import com.employeehub.employee.EmployeeRepository;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final EmployeeRepository employees;
    public ReportController(EmployeeRepository employees) { this.employees = employees; }

    @GetMapping("/employees.csv")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> employeeCsv() {
        StringBuilder csv = new StringBuilder("Employee ID,Full name,Email,Department,Designation,Date of joining,Employment type,Status,Work location\r\n");
        List<Employee> records = employees.findAll(org.springframework.data.domain.Sort.by("fullName"));
        for (Employee employee : records) {
            csv.append(row(employee.getEmployeeId())).append(',')
                    .append(row(employee.getFullName())).append(',')
                    .append(row(employee.getEmail())).append(',')
                    .append(row(employee.getDepartment())).append(',')
                    .append(row(employee.getDesignation())).append(',')
                    .append(row(employee.getDateOfJoining() == null ? "" : employee.getDateOfJoining().toString())).append(',')
                    .append(row(employee.getEmploymentType() == null ? "" : employee.getEmploymentType().name())).append(',')
                    .append(row(employee.getStatus().name())).append(',')
                    .append(row(employee.getWorkLocation())).append("\r\n");
        }
        byte[] content = ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"employee-report.csv\"").body(content);
    }

    private String row(String value) {
        String safe = value == null ? "" : value;
        String expression = safe.stripLeading();
        if (!expression.isEmpty() && "=+-@".indexOf(expression.charAt(0)) >= 0) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
