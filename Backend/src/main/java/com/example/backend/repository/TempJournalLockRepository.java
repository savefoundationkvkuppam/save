package com.example.backend.repository;

import com.example.backend.entity.TempJournalLock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TempJournalLockRepository extends JpaRepository<TempJournalLock, Long> {
    Optional<TempJournalLock> findTopByVazhvathramCodeAndMonthOrderByIdDesc(String vazhvathramCode, String month);

    Optional<TempJournalLock> findTopByVazhvathramCodeAndClusterNameAndMonthOrderByIdDesc(String vazhvathramCode, String clusterName, String month);

    List<TempJournalLock> findByMonth(String month);
}
