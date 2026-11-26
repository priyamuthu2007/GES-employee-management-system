package com.employeehub.department;

import com.employeehub.employee.EmployeeRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/departments")
@Transactional
public class DepartmentController {
    private final DepartmentRepository departments;
    private final EmployeeRepository employees;

    public DepartmentController(DepartmentRepository departments, EmployeeRepository employees) {
        this.departments = departments;
        this.employees = employees;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<DepartmentView> list() {
        return departments.findDepartmentStatistics().stream()
                .map(row -> new DepartmentView((Long) row[0], (String) row[1], (Long) row[2], (Boolean) row[3]))
                .toList();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public DepartmentView create(@Valid @RequestBody DepartmentRequest request) {
        String name = request.name().trim();
        if (departments.findByNameIgnoreCase(name).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A department with this name already exists");
        }
        try {
            return view(departments.saveAndFlush(new Department(name)));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A department with this name already exists");
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public DepartmentView update(@PathVariable Long id, @Valid @RequestBody DepartmentRequest request) {
        Department department = find(id);
        String name = request.name().trim();
        Department duplicate = departments.findByNameIgnoreCase(name).orElse(null);
        if (duplicate != null && !duplicate.getId().equals(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A department with this name already exists");
        }
        department.setName(name);
        try {
            Department saved = departments.saveAndFlush(department);
            employees.renameDepartmentAssignments(id, saved.getName());
            return view(saved);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A department with this name already exists");
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        Department department = find(id);
        department.setActive(false);
        departments.save(department);
    }

    @PutMapping("/{id}/activation")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN')")
    public DepartmentView setActivation(@PathVariable Long id, @RequestParam boolean active) {
        Department department = find(id);
        department.setActive(active);
        Department saved = departments.save(department);
        return view(saved);
    }

    private Department find(Long id) {
        return departments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Department not found"));
    }

    private DepartmentView view(Department department) {
        return new DepartmentView(department.getId(), department.getName(), employees.countByDepartmentId(department.getId()), department.isActive());
    }

    public record DepartmentRequest(@NotBlank @Size(max = 255) String name) {}
    public record DepartmentView(Long id, String name, Long employeeCount, boolean active) {}
}
