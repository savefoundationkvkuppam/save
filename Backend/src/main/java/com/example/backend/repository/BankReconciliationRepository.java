package com.example.backend.repository;

import com.example.backend.entity.BankReconciliation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BankReconciliationRepository extends JpaRepository<BankReconciliation, Long> {
}
