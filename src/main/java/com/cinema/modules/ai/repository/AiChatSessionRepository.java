package com.cinema.modules.ai.repository;

import com.cinema.modules.ai.entity.AiChatSession;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AiChatSessionRepository extends JpaRepository<AiChatSession, Long> {

    Optional<AiChatSession> findByIdAndUserId(Long id, Long userId);

    @Query("""
            select aiChatSession from AiChatSession aiChatSession
            where aiChatSession.userId = :userId
            order by aiChatSession.updatedAt desc, aiChatSession.id desc
            """)
    List<AiChatSession> findRecentByUserId(@Param("userId") Long userId, Pageable pageable);
}
