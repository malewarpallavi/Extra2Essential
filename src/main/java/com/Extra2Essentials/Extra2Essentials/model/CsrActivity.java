package com.Extra2Essentials.Extra2Essentials.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDate;

@Entity
@Table(name = "csr_activities")
@Data
public class CsrActivity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long companyId;
    private String type;
    private double amount;
    private LocalDate date;
    private String description;
    private String ngo;
}
