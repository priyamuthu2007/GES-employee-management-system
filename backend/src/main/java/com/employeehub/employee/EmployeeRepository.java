package com.employeehub.employee;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    boolean existsByEmployeeIdIgnoreCase(String employeeId);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);
    default Page<Employee> search(String query, Pageable pageable) {
        return search(query, "", pageable);
    }
    @Query("""
        select e from Employee e where
        (:department = '' or lower(coalesce(e.department, '')) = lower(:department)) and
        (:query = '' or
        lower(e.fullName) like lower(concat('%', :query, '%')) or
        lower(e.employeeId) like lower(concat('%', :query, '%')) or
        lower(e.email) like lower(concat('%', :query, '%')) or
        lower(coalesce(e.department, '')) like lower(concat('%', :query, '%')) or
        lower(coalesce(e.designation, '')) like lower(concat('%', :query, '%')))
        """)
    Page<Employee> search(@Param("query") String query, @Param("department") String department, Pageable pageable);
    @Query("select count(e) from Employee e where e.departmentRef.id = :departmentId")
    long countByDepartmentId(@Param("departmentId") Long departmentId);
    @Modifying
    @Query(value = "update employees set department = :newName, updated_at = CURRENT_TIMESTAMP where department_id = :departmentId",
            nativeQuery = true)
    int renameDepartmentAssignments(@Param("departmentId") Long departmentId, @Param("newName") String newName);
    long countByStatus(Employee.Status status);
    long countByDateOfJoiningAfter(LocalDate date);
    List<Employee> findTop5ByOrderByCreatedAtDesc();
    List<Employee> findTop5ByOrderByUpdatedAtDesc();
    @Query("select count(distinct e.department) from Employee e where e.department is not null and e.department <> ''")
    long countDepartments();
    @Query("select e.department, count(e) from Employee e where e.department is not null and e.department <> '' group by e.department order by count(e) desc")
    List<Object[]> countByDepartment();
}
