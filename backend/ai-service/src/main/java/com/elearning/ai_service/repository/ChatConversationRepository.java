package com.elearning.ai_service.repository;

import com.elearning.ai_service.entity.ChatConversation;
import com.elearning.ai_service.entity.ConversationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ChatConversationRepository extends JpaRepository<ChatConversation, String> {

    Page<ChatConversation> findByUserIdAndStatusOrderByUpdatedAtDesc(
            String userId,
            ConversationStatus status,
            Pageable pageable
    );

    Optional<ChatConversation> findByIdAndUserId(String id, String userId);

    boolean existsByIdAndUserId(String id, String userId);
}
