package com.example.backend.repository;

import com.example.backend.entity.SubLedger;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubLedgerRepository extends JpaRepository<SubLedger, Long> {
    boolean existsBySlCode(String slCode);
}
