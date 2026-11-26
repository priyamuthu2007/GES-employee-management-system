package com.employeehub.department;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface DepartmentRepository extends JpaRepository<Department, Long> {
    Optional<Department> findByNameIgnoreCase(String name);
    Optional<Department> findByNameIgnoreCaseAndActiveTrue(String name);

    @Query("""
            select d.id, d.name, count(e.id), d.active
            from Department d left join Employee e on e.departmentRef = d
            group by d.id, d.name, d.active
            order by lower(d.name)
            """)
    List<Object[]> findDepartmentStatistics();
}
