package com.example.backend.repository;

import com.example.backend.entity.PasswordResetRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PasswordResetRequestRepository extends JpaRepository<PasswordResetRequest, Long> {
    List<PasswordResetRequest> findByStatusOrderByIdDesc(String status);
    boolean existsByUserIdAndStatus(String userId, String status);
}
