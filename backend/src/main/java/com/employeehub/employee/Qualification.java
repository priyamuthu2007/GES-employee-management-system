package com.employeehub.employee;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "qualifications")
@BatchSize(size = 32)
@Getter @Setter @NoArgsConstructor
public class Qualification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(nullable = false)
    private Employee employee;
    @Column(nullable = false) private String qualification;
    private String institution;
    private String university;
    private Integer graduationYear;
    private String grade;
    @OneToMany(mappedBy = "qualification")
    private List<EmployeeDocument> certificates = new ArrayList<>();
}
