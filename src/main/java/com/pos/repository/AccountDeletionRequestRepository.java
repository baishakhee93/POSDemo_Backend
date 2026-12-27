package com.pos.repository;

import com.pos.entity.AccountDeletionRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccountDeletionRequestRepository extends JpaRepository<AccountDeletionRequest, Long> {
    Optional<AccountDeletionRequest> findFirstByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<AccountDeletionRequest> findFirstByUserIdAndStatusIgnoreCaseOrderByCreatedAtDesc(Long userId, String status);
    List<AccountDeletionRequest> findAllByOrderByCreatedAtDesc();
    List<AccountDeletionRequest> findAllByStatusIgnoreCaseOrderByCreatedAtDesc(String status);
}
