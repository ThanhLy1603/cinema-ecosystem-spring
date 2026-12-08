package com.cinema.modules.ai.repository;

import com.cinema.modules.ai.entity.AiChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AiChatMessageRepository extends JpaRepository<AiChatMessage, Long> {

    @Query("""
            select aiChatMessage from AiChatMessage aiChatMessage
            where aiChatMessage.sessionId = :sessionId
            order by aiChatMessage.id desc
            """)
    List<AiChatMessage> findLatestBySessionId(@Param("sessionId") Long sessionId, Pageable pageable);
}
