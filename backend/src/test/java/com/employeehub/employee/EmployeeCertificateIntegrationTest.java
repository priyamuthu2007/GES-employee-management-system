package com.employeehub.employee;

import com.employeehub.department.Department;
import com.employeehub.department.DepartmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(EmployeeCertificateIntegrationTest.TestSecurityConfig.class)
class EmployeeCertificateIntegrationTest {
    @Autowired EmployeeRepository employees;
    @Autowired DepartmentRepository departments;
    @Autowired QualificationRepository qualifications;
    @Autowired EmploymentRecordRepository employmentRecords;
    @Autowired EmployeeDocumentRepository documents;

    @TestConfiguration
    static class TestSecurityConfig {
        @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(4); }
    }

    @Test
    void qualificationAndCertificateStayScopedToTheCorrectEmployee() {
        Employee alex = employee("EMP-00001", "Alex Morgan", "alex@example.com");
        Employee priya = employee("EMP-00002", "Priya Rao", "priya@example.com");

        Qualification alexDegree = qualification(alex, "Bachelor of Engineering");
        Qualification priyaDegree = qualification(priya, "Master of Science");

        EmployeeDocument alexCertificate = document(alex, alexDegree, "Alex degree certificate");
        document(priya, priyaDegree, "Priya degree certificate");

        Employee reloadedAlex = employees.findById(alex.getId()).orElseThrow();
        Employee reloadedPriya = employees.findById(priya.getId()).orElseThrow();

        assertTrue(reloadedAlex.getQualifications().stream().anyMatch(q -> q.getId().equals(alexDegree.getId())));
        assertTrue(reloadedPriya.getQualifications().stream().anyMatch(q -> q.getId().equals(priyaDegree.getId())));
        assertEquals(List.of(alexCertificate.getId()),
                documents.findByQualificationIdAndDeletedFalseOrderByUploadedAtDesc(alexDegree.getId()).stream().map(EmployeeDocument::getId).toList());
        assertEquals(alex.getId(), documents.findById(alexCertificate.getId()).orElseThrow().getEmployee().getId());
    }

    @Test
    void employeeAndDocumentMetadataPersistAndSurviveRepositoryReload() {
        Employee employee = employee("EMP-00003", "Sam Wilson", "sam@example.com");
        Qualification qualification = qualification(employee, "AWS Solutions Architect");
        EmployeeDocument certificate = document(employee, qualification, "AWS certificate");
        certificate.setIssueDate(LocalDate.of(2025, 1, 10));
        certificate.setExpiryDate(LocalDate.of(2028, 1, 10));
        documents.save(certificate);

        Employee reloaded = employees.findById(employee.getId()).orElseThrow();
        EmployeeDocument reloadedCertificate = documents.findById(certificate.getId()).orElseThrow();

        assertEquals("EMP-00003", reloaded.getEmployeeId());
        assertEquals("AWS Solutions Architect", reloaded.getQualifications().get(0).getQualification());
        assertEquals(LocalDate.of(2025, 1, 10), reloadedCertificate.getIssueDate());
        assertEquals(LocalDate.of(2028, 1, 10), reloadedCertificate.getExpiryDate());
        assertEquals(qualification.getId(), reloadedCertificate.getQualification().getId());
    }

    @Test
    void qualificationAndEmploymentHistoryUpdatesPersist() {
        Employee employee = employee("EMP-00006", "Jordan Lee", "jordan@example.com");
        Qualification qualification = qualification(employee, "Bachelor of Science");
        qualification.setInstitution("Original College");
        qualification.setGraduationYear(2020);
        qualification.setGrade("3.4 CGPA");
        qualifications.save(qualification);

        qualification.setInstitution("Updated College");
        qualification.setGraduationYear(2021);
        qualification.setGrade("85%");
        qualifications.save(qualification);

        EmploymentRecord record = new EmploymentRecord();
        record.setEmployee(employee);
        record.setDesignation("Engineer");
        record.setDepartment("Engineering");
        record.setStartDate(LocalDate.of(2021, 1, 1));
        employee.getEmploymentHistory().add(record);
        employee = employees.saveAndFlush(employee);
        record = employee.getEmploymentHistory().get(0);

        record.setDesignation("Senior Engineer");
        record.setEndDate(LocalDate.of(2024, 12, 31));
        employmentRecords.saveAndFlush(record);

        Employee reloaded = employees.findById(employee.getId()).orElseThrow();
        Qualification reloadedQualification = qualifications.findById(qualification.getId()).orElseThrow();
        EmploymentRecord reloadedRecord = reloaded.getEmploymentHistory().get(0);
        assertEquals("Updated College", reloadedQualification.getInstitution());
        assertEquals(2021, reloadedQualification.getGraduationYear());
        assertEquals("85%", reloadedQualification.getGrade());
        assertEquals("Senior Engineer", reloadedRecord.getDesignation());
        assertEquals(LocalDate.of(2024, 12, 31), reloadedRecord.getEndDate());
    }

    @Test
    void searchUpdateAndDeactivatePersistForEmployeeCrud() {
        Employee employee = employee("EMP-00004", "Taylor Engineer", "taylor@example.com");

        employee.setDesignation("Senior Engineer");
        employee.setDepartment("Platform");
        employee = employees.save(employee);

        assertEquals(1, employees.search("TAY", Pageable.ofSize(20)).getTotalElements());
        assertEquals(1, employees.search("platform", Pageable.ofSize(20)).getTotalElements());
        assertEquals("Senior Engineer", employees.findById(employee.getId()).orElseThrow().getDesignation());

        employee.setStatus(Employee.Status.INACTIVE);
        employees.save(employee);
        assertEquals(Employee.Status.INACTIVE, employees.findById(employee.getId()).orElseThrow().getStatus());
    }

    @Test
    void departmentAssignmentIsPersistedAndSupportsExactFilteringAndStatistics() {
        Department department = departments.save(new Department("Platform"));
        Employee employee = employee("EMP-00005", "Morgan Platform", "morgan@example.com");
        employee.setDepartment(department.getName());
        employee.setDepartmentRef(department);
        employees.save(employee);

        assertEquals(1, employees.countByDepartmentId(department.getId()));
        assertEquals(1, employees.search("", "platform", Pageable.ofSize(20)).getTotalElements());
        assertEquals(0, employees.search("", "Sales", Pageable.ofSize(20)).getTotalElements());

        Object[] statistics = departments.findDepartmentStatistics().get(0);
        assertEquals(department.getId(), statistics[0]);
        assertEquals("Platform", statistics[1]);
        assertEquals(1L, statistics[2]);

        department.setName("Infrastructure");
        departments.saveAndFlush(department);
        assertEquals(1, employees.renameDepartmentAssignments(department.getId(), department.getName()));
        assertEquals(1, employees.search("", "infrastructure", Pageable.ofSize(20)).getTotalElements());
    }

    private Employee employee(String employeeId, String name, String email) {
        Employee employee = new Employee();
        employee.setEmployeeId(employeeId);
        employee.setFullName(name);
        employee.setEmail(email);
        employee.setDepartment("Engineering");
        employee.setDesignation("Engineer");
        employee.setStatus(Employee.Status.ACTIVE);
        return employees.save(employee);
    }

    private Qualification qualification(Employee employee, String name) {
        Qualification qualification = new Qualification();
        qualification.setEmployee(employee);
        qualification.setQualification(name);
        employee.getQualifications().add(qualification);
        return qualifications.save(qualification);
    }

    private EmployeeDocument document(Employee employee, Qualification qualification, String name) {
        EmployeeDocument document = new EmployeeDocument();
        document.setEmployee(employee);
        document.setQualification(qualification);
        document.setName(name);
        document.setCategory(EmployeeDocument.Category.UNDERGRADUATE);
        document.setFileType("pdf");
        document.setStorageKey("test/" + name + ".pdf");
        document.setUploadedBy("test-admin");
        return documents.save(document);
    }
}
