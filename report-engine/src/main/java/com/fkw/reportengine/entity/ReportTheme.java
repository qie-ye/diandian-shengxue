package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_report_theme")
public class ReportTheme {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String themeName;
    private String themeCode;
    private String cssVariables;
    private String description;
    private LocalDateTime createdAt;
}
