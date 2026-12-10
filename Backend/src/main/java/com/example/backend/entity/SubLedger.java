package com.example.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(
    name = "sub_ledger_master",
    uniqueConstraints = @UniqueConstraint(columnNames = "sl_code")
)
public class SubLedger {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gl_code", nullable = false)
    private String glCode;

    @Column(name = "sl_code", nullable = false, unique = true)
    private String slCode;

    @Column(name = "sl_name", nullable = false)
    private String slName;

    private String regionalSlName;

    public Long getId() { return id; }

    public String getGlCode() { return glCode; }
    public void setGlCode(String glCode) { this.glCode = glCode; }

    public String getSlCode() { return slCode; }
    public void setSlCode(String slCode) { this.slCode = slCode; }

    public String getSlName() { return slName; }
    public void setSlName(String slName) { this.slName = slName; }

    public String getRegionalSlName() { return regionalSlName; }
    public void setRegionalSlName(String regionalSlName) { this.regionalSlName = regionalSlName; }
}
