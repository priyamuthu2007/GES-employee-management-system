package com.employeehub.employee;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    boolean existsByEmployeeIdIgnoreCase(String employeeId);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);
    @Query("""
        select e from Employee e where :query = '' or
        lower(e.fullName) like lower(concat('%', :query, '%')) or
        lower(e.employeeId) like lower(concat('%', :query, '%')) or
        lower(e.email) like lower(concat('%', :query, '%')) or
        lower(coalesce(e.department, '')) like lower(concat('%', :query, '%')) or
        lower(coalesce(e.designation, '')) like lower(concat('%', :query, '%'))
        """)
    Page<Employee> search(@Param("query") String query, Pageable pageable);
    long countByStatus(Employee.Status status);
    long countByDateOfJoiningAfter(LocalDate date);
    List<Employee> findTop5ByOrderByCreatedAtDesc();
    List<Employee> findTop5ByOrderByUpdatedAtDesc();
    @Query("select count(distinct e.department) from Employee e where e.department is not null and e.department <> ''")
    long countDepartments();
    @Query("select e.department, count(e) from Employee e where e.department is not null and e.department <> '' group by e.department order by count(e) desc")
    List<Object[]> countByDepartment();
}
