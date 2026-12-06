package com.example.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "bank_reconciliations")
public class BankReconciliation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String bankAccount;
    private String asOnDate;
    private String bookBalance;
    private String passbookBalance;
    private String adjustedBalance;
    private String status;
    private String preparedBy;
    private String createdAt;

    @Column(columnDefinition = "TEXT")
    private String itemsJson;

    public BankReconciliation() {}

    public Long getId() { return id; }
    public String getBankAccount() { return bankAccount; }
    public void setBankAccount(String v) { this.bankAccount = v; }
    public String getAsOnDate() { return asOnDate; }
    public void setAsOnDate(String v) { this.asOnDate = v; }
    public String getBookBalance() { return bookBalance; }
    public void setBookBalance(String v) { this.bookBalance = v; }
    public String getPassbookBalance() { return passbookBalance; }
    public void setPassbookBalance(String v) { this.passbookBalance = v; }
    public String getAdjustedBalance() { return adjustedBalance; }
    public void setAdjustedBalance(String v) { this.adjustedBalance = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { this.status = v; }
    public String getPreparedBy() { return preparedBy; }
    public void setPreparedBy(String v) { this.preparedBy = v; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String v) { this.createdAt = v; }
    public String getItemsJson() { return itemsJson; }
    public void setItemsJson(String v) { this.itemsJson = v; }
}
