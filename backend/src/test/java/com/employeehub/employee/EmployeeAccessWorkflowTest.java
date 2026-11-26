package com.employeehub.employee;

import com.employeehub.department.Department;
import com.employeehub.department.DepartmentRepository;
import com.employeehub.document.DocumentRetentionService;
import com.employeehub.document.DocumentStorageService;
import com.employeehub.document.ReplacedDocumentFile;
import com.employeehub.document.ReplacedDocumentFileRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EmployeeAccessWorkflowTest {
    private static final byte[] PDF = "%PDF-test".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] REPLACEMENT_PDF = "%PDF-replacement".getBytes(StandardCharsets.US_ASCII);

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired DepartmentRepository departments;
    @Autowired EmployeeRepository employees;
    @Autowired QualificationRepository qualifications;
    @Autowired EmployeeDocumentRepository documents;
    @Autowired ActivityEventRepository activity;
    @Autowired DocumentStorageService storage;
    @Autowired DocumentRetentionService retention;
    @Autowired ReplacedDocumentFileRepository replacedFiles;
    @PersistenceContext EntityManager entityManager;

    private final List<Path> testFiles = new ArrayList<>();

    @AfterEach
    void removeStoredTestFiles() throws Exception {
        for (Path testFile : testFiles) Files.deleteIfExists(testFile);
    }

    @Test
    void hrAdminCanManageDepartmentsEmployeesAndProfileDocuments() throws Exception {
        String departmentJson = mockMvc.perform(post("/api/departments")
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"People Operations"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true))
                .andReturn().getResponse().getContentAsString();
        long departmentId = objectMapper.readTree(departmentJson).get("id").asLong();

        String employeeJson = mockMvc.perform(post("/api/employees")
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "employeeId":"TEST-001",
                                  "fullName":"Test Employee",
                                  "email":"test.employee@example.test",
                                  "phone":"555-0100",
                                  "address":"Test address",
                                  "department":"People Operations",
                                  "designation":"Analyst",
                                  "status":"ACTIVE",
                                  "technicalSkills":"Testing"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.department").value("People Operations"))
                .andReturn().getResponse().getContentAsString();
        long employeeId = objectMapper.readTree(employeeJson).get("id").asLong();

        mockMvc.perform(put("/api/departments/{id}", departmentId)
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"People and Culture"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("People and Culture"));

        mockMvc.perform(get("/api/employees")
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .param("q", "test-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].employeeId").value("TEST-001"));

        mockMvc.perform(put("/api/employees/{id}", employeeId)
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "employeeId":"TEST-001",
                                  "fullName":"Updated Test Employee",
                                  "email":"test.employee@example.test",
                                  "department":"People and Culture",
                                  "phone":"555-0100",
                                  "designation":"Senior Analyst",
                                  "status":"ACTIVE"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Updated Test Employee"));

        String qualificationJson = mockMvc.perform(post("/api/employees/{id}/qualifications", employeeId)
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "qualification":"Bachelor of Science",
                                  "institution":"Test University",
                                  "university":"Test University",
                                  "graduationYear":2022,
                                  "grade":"3.8 CGPA"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long qualificationId = objectMapper.readTree(qualificationJson).get("qualifications").get(0).get("id").asLong();

        MockMultipartFile documentFile = new MockMultipartFile("file", "degree.pdf", "application/pdf", PDF);
        String uploadedDocument = mockMvc.perform(multipart("/api/employees/{id}/documents", employeeId)
                        .file(documentFile)
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .param("name", "Degree certificate")
                        .param("category", "UNDERGRADUATE")
                        .param("qualificationId", Long.toString(qualificationId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long documentId = objectMapper.readTree(uploadedDocument).get("id").asLong();
        testFiles.add(storage.resolve(documents.findById(documentId).orElseThrow().getStorageKey()));

        mockMvc.perform(post("/api/employees/{id}/employment-history", employeeId)
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "designation":"Associate",
                                  "department":"People and Culture",
                                  "startDate":"2020-01-01",
                                  "endDate":"2021-12-31"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/documents/{id}/verification", documentId)
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .param("status", "VERIFIED")
                        .param("viewerDownloadAllowed", "true"))
                .andExpect(status().isOk());

        entityManager.clear();
        mockMvc.perform(get("/api/employees/{id}", employeeId)
                        .with(user("hr@example.test").roles("HR_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("555-0100"))
                .andExpect(jsonPath("$.qualifications", hasSize(1)))
                .andExpect(jsonPath("$.documents", hasSize(1)))
                .andExpect(jsonPath("$.employmentHistory", hasSize(1)));

        mockMvc.perform(get("/api/documents/{id}/download", documentId)
                        .with(user("hr@example.test").roles("HR_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(PDF));

        mockMvc.perform(delete("/api/documents/{id}", documentId)
                        .with(user("hr@example.test").roles("HR_ADMIN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/employees/{id}/activation", employeeId)
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .param("status", "INACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mockMvc.perform(get("/api/employees/{id}", employeeId)
                        .with(user("hr@example.test").roles("HR_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mockMvc.perform(put("/api/employees/{id}/activation", employeeId)
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(delete("/api/departments/{id}", departmentId)
                        .with(user("hr@example.test").roles("HR_ADMIN")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/departments")
                        .with(user("hr@example.test").roles("HR_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].active").value(false))
                .andExpect(jsonPath("$[0].employeeCount").value(1));
        mockMvc.perform(post("/api/employees")
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Inactive Department Test",
                                  "email":"inactive.department@example.test",
                                  "department":"People and Culture",
                                  "designation":"Analyst"
                                }
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/departments/{id}/activation", departmentId)
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        org.junit.jupiter.api.Assertions.assertTrue(employees.existsById(employeeId));
        org.junit.jupiter.api.Assertions.assertTrue(departments.existsById(departmentId));
    }

    @Test
    void viewerCannotWriteAndOnlySeesVerifiedAuthorizedDocuments() throws Exception {
        Department department = departments.saveAndFlush(new Department("Viewer Test Department"));
        Employee employee = new Employee();
        employee.setEmployeeId("VIEWER-001");
        employee.setFullName("Viewer Profile Test");
        employee.setEmail("viewer.profile@example.test");
        employee.setPhone("555-0110");
        employee.setAddress("Private test address");
        employee.setDepartment(department.getName());
        employee.setDepartmentRef(department);
        employee.setDesignation("Engineer");
        employee = employees.saveAndFlush(employee);

        EmployeeDocument pending = storedDocument(employee, "Pending test record", false,
                EmployeeDocument.VerificationStatus.PENDING);
        EmployeeDocument authorized = storedDocument(employee, "Authorized test record", true,
                EmployeeDocument.VerificationStatus.VERIFIED);
        employees.flush();
        long employeeId = employee.getId();
        entityManager.clear();

        mockMvc.perform(get("/api/employees/{id}", employeeId)
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value(nullValue()))
                .andExpect(jsonPath("$.address").value(nullValue()))
                .andExpect(jsonPath("$.documents", hasSize(1)))
                .andExpect(jsonPath("$.documents[0].name").value("Authorized test record"));

        mockMvc.perform(get("/api/documents/{id}/download", pending.getId())
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/documents/{id}/download", authorized.getId())
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/documents/{id}/metadata", authorized.getId())
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Changed document",
                                  "category":"OTHER"
                                }
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/documents/{id}/verification", authorized.getId())
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .param("status", "REJECTED"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/documents/{id}", authorized.getId())
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/departments/{id}", department.getId())
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/employees/{id}", employeeId)
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Changed Viewer Test",
                                  "email":"viewer.profile@example.test",
                                  "department":"Viewer Test Department",
                                  "designation":"Engineer"
                                }
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/employees/{id}/qualifications", employeeId)
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"qualification":"Unauthorized qualification"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/departments")
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Viewer Forbidden Department"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/departments/{id}", department.getId())
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Changed Department"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/employees/{id}/activation", employeeId)
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .param("status", "INACTIVE"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/employees")
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Not Allowed","email":"not.allowed@example.test"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/employees/{id}/documents", employeeId)
                        .file(new MockMultipartFile("file", "forbidden.pdf", "application/pdf", PDF))
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewerPrivacyRedactionAppliesAcrossProfileDashboardPhotoAndActivityApis() throws Exception {
        Department department = departments.saveAndFlush(new Department("Privacy Test Department"));
        Employee employee = new Employee();
        employee.setEmployeeId("PRIVACY-001");
        employee.setFullName("Synthetic Privacy Test");
        employee.setEmail("privacy.test@example.test");
        employee.setPhone("555-0199");
        employee.setDateOfBirth(LocalDate.of(1990, 1, 2));
        employee.setGender("Synthetic");
        employee.setAddress("Synthetic private address");
        employee.setEmergencyContactName("Synthetic contact");
        employee.setEmergencyContactPhone("555-0188");
        employee.setDepartment(department.getName());
        employee.setDepartmentRef(department);
        employee.setDesignation("Synthetic Analyst");
        employee.setPreviousExperience("Sensitive synthetic experience narrative");
        DocumentStorageService.StoredFile photo = storage.storeImage(new MockMultipartFile(
                "file", "synthetic.png", "image/png",
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}));
        testFiles.add(storage.resolve(photo.key()));
        employee.setProfilePhotoKey(photo.key());

        Qualification qualification = new Qualification();
        qualification.setEmployee(employee);
        qualification.setQualification("Synthetic qualification");
        qualification.setInstitution("Synthetic institution");
        employee.getQualifications().add(qualification);

        EmploymentRecord record = new EmploymentRecord();
        record.setEmployee(employee);
        record.setDesignation("Synthetic prior role");
        record.setDepartment("Synthetic prior department");
        record.setStartDate(LocalDate.of(2020, 1, 1));
        record.setNotes("Sensitive synthetic employment narrative");
        employee.getEmploymentHistory().add(record);
        employee = employees.saveAndFlush(employee);

        LocalDate expiryDate = LocalDate.now().plusDays(10);
        EmployeeDocument authorized = storedDocument(employee, "Authorized synthetic certificate", true,
                EmployeeDocument.VerificationStatus.VERIFIED);
        authorized.setExpiryDate(expiryDate);
        documents.saveAndFlush(authorized);
        EmployeeDocument unverified = storedDocument(employee, "Unverified synthetic certificate", true,
                EmployeeDocument.VerificationStatus.PENDING);
        unverified.setExpiryDate(expiryDate);
        documents.saveAndFlush(unverified);
        EmployeeDocument unauthorized = storedDocument(employee, "Restricted synthetic certificate", false,
                EmployeeDocument.VerificationStatus.VERIFIED);
        unauthorized.setExpiryDate(expiryDate);
        documents.saveAndFlush(unauthorized);
        activity.saveAndFlush(new ActivityEvent(employee.getId(), "synthetic-admin@example.test",
                "SYNTHETIC_EVENT", "Sensitive synthetic activity narrative"));

        long employeeId = employee.getId();
        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/api/employees/{id}", employeeId)
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Synthetic Privacy Test"))
                .andExpect(jsonPath("$.phone").value(nullValue()))
                .andExpect(jsonPath("$.dateOfBirth").value(nullValue()))
                .andExpect(jsonPath("$.gender").value(nullValue()))
                .andExpect(jsonPath("$.address").value(nullValue()))
                .andExpect(jsonPath("$.emergencyContactName").value(nullValue()))
                .andExpect(jsonPath("$.emergencyContactPhone").value(nullValue()))
                .andExpect(jsonPath("$.previousExperience").value(nullValue()))
                .andExpect(jsonPath("$.photoUrl").value(nullValue()))
                .andExpect(jsonPath("$.qualifications[0].qualification").value("Synthetic qualification"))
                .andExpect(jsonPath("$.employmentHistory[0].designation").value("Synthetic prior role"))
                .andExpect(jsonPath("$.employmentHistory[0].notes").value(nullValue()))
                .andExpect(jsonPath("$.documents", hasSize(1)))
                .andExpect(jsonPath("$.documents[0].name").value("Authorized synthetic certificate"));

        mockMvc.perform(get("/api/employees")
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .param("q", "PRIVACY-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].phone").value(nullValue()))
                .andExpect(jsonPath("$.content[0].previousExperience").value(nullValue()))
                .andExpect(jsonPath("$.content[0].photoUrl").value(nullValue()))
                .andExpect(jsonPath("$.content[0].employmentHistory[0].notes").value(nullValue()));

        mockMvc.perform(get("/api/employees/{id}/photo", employeeId)
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/employees/{id}/activity", employeeId)
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/dashboard")
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recentEmployees[0].photoUrl").value(nullValue()))
                .andExpect(jsonPath("$.expiringDocuments", hasSize(1)))
                .andExpect(jsonPath("$.expiringDocuments[0].name").value("Authorized synthetic certificate"));

        for (String role : List.of("HR_ADMIN", "SUPER_ADMIN")) {
            mockMvc.perform(get("/api/employees/{id}", employeeId)
                            .with(user("admin@example.test").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.phone").value("555-0199"))
                    .andExpect(jsonPath("$.previousExperience").value("Sensitive synthetic experience narrative"))
                    .andExpect(jsonPath("$.photoUrl").value("/employees/" + employeeId + "/photo"))
                    .andExpect(jsonPath("$.employmentHistory[0].notes").value("Sensitive synthetic employment narrative"));
            mockMvc.perform(get("/api/employees/{id}/photo", employeeId)
                            .with(user("admin@example.test").roles(role)))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/employees/{id}/activity", employeeId)
                            .with(user("admin@example.test").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].summary").value("Sensitive synthetic activity narrative"));
            mockMvc.perform(get("/api/dashboard")
                            .with(user("admin@example.test").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.recentEmployees[0].photoUrl").value("/employees/" + employeeId + "/photo"))
                    .andExpect(jsonPath("$.expiringDocuments", hasSize(3)));
        }
    }

    @Test
    void superAdminCanManageDepartmentsAndRetainDeleteDocuments() throws Exception {
        mockMvc.perform(post("/api/departments")
                        .with(user("super@example.test").roles("SUPER_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Super Admin Test Department"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true));

        Department department = departments.findByNameIgnoreCase("Super Admin Test Department").orElseThrow();
        Employee employee = new Employee();
        employee.setEmployeeId("SUPER-001");
        employee.setFullName("Super Admin Test Profile");
        employee.setEmail("super.profile@example.test");
        employee.setDepartment(department.getName());
        employee.setDepartmentRef(department);
        employee.setDesignation("Tester");
        employee = employees.saveAndFlush(employee);
        EmployeeDocument document = storedDocument(employee, "Retained test document", false,
                EmployeeDocument.VerificationStatus.PENDING);
        Path storedFile = storage.resolve(document.getStorageKey());

        mockMvc.perform(delete("/api/documents/{id}", document.getId())
                        .with(user("super@example.test").roles("SUPER_ADMIN")))
                .andExpect(status().isNoContent());

        org.junit.jupiter.api.Assertions.assertTrue(documents.findById(document.getId()).orElseThrow().isDeleted());
        org.junit.jupiter.api.Assertions.assertTrue(Files.exists(storedFile));
    }

    @Test
    void viewerCannotUseEmployeeOrDocumentIdChangesToAccessRestrictedDocuments() throws Exception {
        Department department = departments.saveAndFlush(new Department("Cross Employee Test Department"));
        Employee permittedEmployee = employeeRecord(department, "CROSS-001", "permitted@example.test");
        Employee otherEmployee = employeeRecord(department, "CROSS-002", "other@example.test");
        EmployeeDocument permittedDocument = storedDocument(permittedEmployee, "Permitted test document", true,
                EmployeeDocument.VerificationStatus.VERIFIED);
        EmployeeDocument restrictedDocument = storedDocument(otherEmployee, "Restricted test document", false,
                EmployeeDocument.VerificationStatus.VERIFIED);
        employees.flush();
        Long permittedEmployeeId = permittedEmployee.getId();
        Long otherEmployeeId = otherEmployee.getId();
        Long permittedDocumentId = permittedDocument.getId();
        Long restrictedDocumentId = restrictedDocument.getId();
        entityManager.clear();

        mockMvc.perform(get("/api/employees/{id}", permittedEmployeeId)
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documents", hasSize(1)))
                .andExpect(jsonPath("$.documents[0].name").value("Permitted test document"));

        mockMvc.perform(get("/api/documents/{id}/download", permittedDocumentId)
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));

        mockMvc.perform(get("/api/employees/{id}", otherEmployeeId)
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value(nullValue()))
                .andExpect(jsonPath("$.address").value(nullValue()))
                .andExpect(jsonPath("$.documents", hasSize(0)));

        mockMvc.perform(get("/api/documents/{id}/download", restrictedDocumentId)
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/documents/{id}/replace", restrictedDocumentId)
                        .file(new MockMultipartFile("file", "unauthorized-replacement.pdf", "application/pdf", REPLACEMENT_PDF))
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .with(request -> {
                            request.setMethod("PUT");
                            return request;
                        }))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/documents/{id}/download", restrictedDocumentId)
                        .with(user("hr@example.test").roles("HR_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));
    }

    @Test
    void unauthenticatedRequestsCannotAccessProtectedEmployeeDocumentDashboardOrAdminApis() throws Exception {
        Department department = departments.saveAndFlush(new Department("Unauthenticated Test Department"));
        Employee employee = employeeRecord(department, "UNAUTH-001", "unauthenticated@example.test");
        EmployeeDocument document = storedDocument(employee, "Unauthenticated test document", true,
                EmployeeDocument.VerificationStatus.VERIFIED);
        long employeeId = employee.getId();
        long documentId = document.getId();

        assertUnauthenticated(get("/api/employees"));
        assertUnauthenticated(get("/api/employees/{id}", employeeId));
        assertUnauthenticated(get("/api/documents/{id}/download", documentId));
        assertUnauthenticated(get("/api/documents/{id}/download", documentId)); // Preview uses the same protected file endpoint.
        assertUnauthenticated(multipart("/api/employees/{id}/documents", employeeId)
                .file(new MockMultipartFile("file", "unauthenticated.pdf", "application/pdf", PDF)));
        assertUnauthenticated(multipart("/api/documents/{id}/replace", documentId)
                .file(new MockMultipartFile("file", "unauthenticated-replacement.pdf", "application/pdf", REPLACEMENT_PDF))
                .with(request -> {
                    request.setMethod("PUT");
                    return request;
                }));
        assertUnauthenticated(get("/api/dashboard"));
        assertUnauthenticated(get("/api/admin/users"));
    }

    @Test
    void replacedFilesRemainDuringRetentionThenCleanupDeletesAndAuditsThem() throws Exception {
        Department department = departments.saveAndFlush(new Department("Retention Test Department"));
        Employee employee = employeeRecord(department, "RETAIN-001", "retention@example.test");
        EmployeeDocument document = storedDocument(employee, "Original retained certificate", false,
                EmployeeDocument.VerificationStatus.PENDING);
        long employeeId = employee.getId();
        long documentId = document.getId();
        String oldStorageKey = document.getStorageKey();
        Path oldFile = storage.resolve(oldStorageKey);

        mockMvc.perform(multipart("/api/documents/{id}/replace", documentId)
                        .file(new MockMultipartFile("file", "retained-replacement.pdf", "application/pdf", REPLACEMENT_PDF))
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .with(request -> {
                            request.setMethod("PUT");
                            return request;
                        }))
                .andExpect(status().isOk());

        ReplacedDocumentFile reference = replacedFiles.findAll().stream()
                .filter(file -> file.getDocumentId().equals(documentId))
                .findFirst().orElseThrow();
        testFiles.add(oldFile);
        testFiles.add(storage.resolve(documents.findById(documentId).orElseThrow().getStorageKey()));
        org.junit.jupiter.api.Assertions.assertEquals(oldStorageKey, reference.getStorageKey());
        org.junit.jupiter.api.Assertions.assertEquals("hr@example.test", reference.getReplacedBy());
        org.junit.jupiter.api.Assertions.assertTrue(reference.getRetainUntil().isAfter(Instant.now().plusSeconds(89L * 24 * 60 * 60)));
        org.junit.jupiter.api.Assertions.assertTrue(Files.exists(oldFile));
        org.junit.jupiter.api.Assertions.assertEquals(0, retention.cleanupExpiredFiles());
        org.junit.jupiter.api.Assertions.assertTrue(Files.exists(oldFile));

        reference.setRetainUntil(Instant.now().minusSeconds(1));
        replacedFiles.saveAndFlush(reference);
        org.junit.jupiter.api.Assertions.assertEquals(1, retention.cleanupExpiredFiles());
        org.junit.jupiter.api.Assertions.assertFalse(Files.exists(oldFile));
        ReplacedDocumentFile cleaned = replacedFiles.findById(reference.getId()).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(ReplacedDocumentFile.CleanupStatus.DELETED, cleaned.getCleanupStatus());
        org.junit.jupiter.api.Assertions.assertNotNull(cleaned.getCleanedAt());
        org.junit.jupiter.api.Assertions.assertTrue(activity.findTop20ByEmployeeIdOrderByOccurredAtDesc(employeeId).stream()
                .anyMatch(event -> event.getAction().equals("DOCUMENT_FILE_CLEANED")
                        && event.getActor().equals("system:document-retention")));
    }

    @Test
    void cleanupNeverDeletesAnActiveDocumentAndRecordsStorageFailures() throws Exception {
        Department department = departments.saveAndFlush(new Department("Cleanup Safety Test Department"));
        Employee employee = employeeRecord(department, "CLEANUP-001", "cleanup@example.test");
        EmployeeDocument activeDocument = storedDocument(employee, "Still active", false,
                EmployeeDocument.VerificationStatus.PENDING);
        Path activeFile = storage.resolve(activeDocument.getStorageKey());
        ReplacedDocumentFile inUse = new ReplacedDocumentFile(activeDocument.getId(), employee.getId(),
                activeDocument.getStorageKey(), "hr@example.test", Instant.now().minusSeconds(100),
                Instant.now().minusSeconds(1));
        inUse = replacedFiles.saveAndFlush(inUse);
        ReplacedDocumentFile invalidKey = new ReplacedDocumentFile(activeDocument.getId(), employee.getId(),
                "../outside.pdf", "hr@example.test", Instant.now().minusSeconds(100), Instant.now().minusSeconds(1));
        invalidKey = replacedFiles.saveAndFlush(invalidKey);
        Long inUseId = inUse.getId();
        Long invalidKeyId = invalidKey.getId();
        testFiles.add(activeFile);

        org.junit.jupiter.api.Assertions.assertEquals(2, retention.cleanupExpiredFiles());
        org.junit.jupiter.api.Assertions.assertTrue(Files.exists(activeFile));
        org.junit.jupiter.api.Assertions.assertEquals(ReplacedDocumentFile.CleanupStatus.IN_USE,
                replacedFiles.findById(inUseId).orElseThrow().getCleanupStatus());
        ReplacedDocumentFile failed = replacedFiles.findById(invalidKeyId).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(ReplacedDocumentFile.CleanupStatus.FAILED, failed.getCleanupStatus());
        org.junit.jupiter.api.Assertions.assertEquals("IllegalArgumentException", failed.getCleanupError());
        org.junit.jupiter.api.Assertions.assertTrue(activity.findTop20ByEmployeeIdOrderByOccurredAtDesc(employee.getId()).stream()
                .anyMatch(event -> event.getAction().equals("DOCUMENT_CLEANUP_SKIPPED")));
        org.junit.jupiter.api.Assertions.assertTrue(activity.findTop20ByEmployeeIdOrderByOccurredAtDesc(employee.getId()).stream()
                .anyMatch(event -> event.getAction().equals("DOCUMENT_CLEANUP_FAILED")));
    }

    private Employee employeeRecord(Department department, String employeeId, String email) {
        Employee employee = new Employee();
        employee.setEmployeeId(employeeId);
        employee.setFullName("Synthetic Security Test");
        employee.setEmail(email);
        employee.setPhone("555-0100");
        employee.setAddress("Synthetic test address");
        employee.setDepartment(department.getName());
        employee.setDepartmentRef(department);
        employee.setDesignation("Security Test");
        return employees.saveAndFlush(employee);
    }

    private void assertUnauthenticated(MockHttpServletRequestBuilder request) throws Exception {
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();
        assertTrue(status == 401 || status == 403,
                "Expected unauthenticated request to be rejected with 401 or 403, got " + status);
    }

    @Test
    void replacingVerifiedCertificateResetsViewerAccessAndRecordsAudit() throws Exception {
        Department department = departments.saveAndFlush(new Department("Replacement Test Department"));
        Employee employee = new Employee();
        employee.setEmployeeId("REPLACE-001");
        employee.setFullName("Replacement Test Employee");
        employee.setEmail("replacement.test@example.test");
        employee.setDepartment(department.getName());
        employee.setDepartmentRef(department);
        employee.setDesignation("Tester");
        employee = employees.saveAndFlush(employee);

        EmployeeDocument document = storedDocument(employee, "Original certificate", true,
                EmployeeDocument.VerificationStatus.VERIFIED);
        Long employeeId = employee.getId();
        Long documentId = document.getId();
        String oldStorageKey = document.getStorageKey();
        MockMultipartFile replacement = new MockMultipartFile("file", "replacement.pdf", "application/pdf", REPLACEMENT_PDF);

        mockMvc.perform(multipart("/api/documents/{id}/replace", documentId)
                        .file(replacement)
                        .with(user("viewer@example.test").roles("VIEWER"))
                        .with(request -> {
                            request.setMethod("PUT");
                            return request;
                        }))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/documents/{id}/replace", documentId)
                        .file(replacement)
                        .with(user("hr@example.test").roles("HR_ADMIN"))
                        .with(request -> {
                            request.setMethod("PUT");
                            return request;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.viewerDownloadAllowed").value(false));

        entityManager.flush();
        entityManager.clear();
        EmployeeDocument replaced = documents.findById(documentId).orElseThrow();
        testFiles.add(storage.resolve(replaced.getStorageKey()));
        org.junit.jupiter.api.Assertions.assertEquals(employeeId, replaced.getEmployee().getId());
        org.junit.jupiter.api.Assertions.assertNotEquals(oldStorageKey, replaced.getStorageKey());
        org.junit.jupiter.api.Assertions.assertEquals(EmployeeDocument.VerificationStatus.PENDING, replaced.getVerificationStatus());
        org.junit.jupiter.api.Assertions.assertFalse(replaced.isViewerDownloadAllowed());

        mockMvc.perform(get("/api/documents/{id}/download", documentId)
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/documents/{id}/download", documentId)
                        .with(user("hr@example.test").roles("HR_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().bytes(REPLACEMENT_PDF));

        mockMvc.perform(get("/api/employees/{id}", employeeId)
                        .with(user("viewer@example.test").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documents", hasSize(0)));

        var replacementEvent = activity.findTop20ByEmployeeIdOrderByOccurredAtDesc(employeeId).stream()
                .filter(event -> event.getAction().equals("DOCUMENT_REPLACED"))
                .findFirst()
                .orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals("hr@example.test", replacementEvent.getActor());
        org.junit.jupiter.api.Assertions.assertNotNull(replacementEvent.getOccurredAt());
        org.junit.jupiter.api.Assertions.assertTrue(Files.exists(storage.resolve(oldStorageKey)));
    }

    private EmployeeDocument storedDocument(Employee employee, String name, boolean viewerAllowed,
                                            EmployeeDocument.VerificationStatus verificationStatus) throws Exception {
        DocumentStorageService.StoredFile stored = storage.store(
                new MockMultipartFile("file", "test.pdf", "application/pdf", PDF));
        testFiles.add(storage.resolve(stored.key()));
        EmployeeDocument document = new EmployeeDocument();
        document.setEmployee(employee);
        document.setName(name);
        document.setCategory(EmployeeDocument.Category.OTHER);
        document.setFileType(stored.extension());
        document.setStorageKey(stored.key());
        document.setUploadedBy("test-admin");
        document.setViewerDownloadAllowed(viewerAllowed);
        document.setVerificationStatus(verificationStatus);
        return documents.saveAndFlush(document);
    }
}
