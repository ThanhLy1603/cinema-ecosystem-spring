package com.cinema.modules.ai.repository;

import com.cinema.modules.ai.entity.AiKnowledgeArticle;
import com.cinema.modules.ai.enums.KnowledgeCategory;
import com.cinema.modules.ai.repository.projection.KnowledgeMatchRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Repository
public interface AiKnowledgeArticleRepository extends JpaRepository<AiKnowledgeArticle, Long> {

    @Query("""
            select aiKnowledgeArticle from AiKnowledgeArticle aiKnowledgeArticle
            order by aiKnowledgeArticle.category, aiKnowledgeArticle.title, aiKnowledgeArticle.id
            """)
    List<AiKnowledgeArticle> findAllOrdered();

    List<AiKnowledgeArticle> findByCategory(KnowledgeCategory category);

    @Query(value = """
            select id from ai_knowledge_base
            where embedded_at is null or embedding is null or embedding_model is distinct from :embeddingModel
            order by is_active desc, id
            limit :limit
            """, nativeQuery = true)
    List<Long> findIdsNeedingEmbedding(@Param("embeddingModel") String embeddingModel, @Param("limit") int limit);

    @Query(value = """
            select count(*) from ai_knowledge_base
            where embedded_at is null or embedding is null or embedding_model is distinct from :embeddingModel
            """, nativeQuery = true)
    long countNeedingEmbedding(@Param("embeddingModel") String embeddingModel);

    @Transactional
    @Modifying
    @Query(value = """
            update ai_knowledge_base
            set embedding = cast(:embedding as vector), embedded_at = :embeddedAt, embedding_model = :embeddingModel
            where id = :id and version = :version
            """, nativeQuery = true)
    int storeEmbedding(
            @Param("id") Long id, @Param("version") long version, @Param("embedding") String embedding,
            @Param("embeddedAt") Instant embeddedAt, @Param("embeddingModel") String embeddingModel);

    @Query(value = """
            select id, category, title, content,
                   1 - (embedding <=> cast(:queryEmbedding as vector)) as similarity
            from ai_knowledge_base
            where is_active = true
              and embedded_at is not null
              and embedding is not null
              and embedding_model = :embeddingModel
            order by embedding <=> cast(:queryEmbedding as vector)
            limit :limit
            """, nativeQuery = true)
    List<KnowledgeMatchRow> findNearest(
            @Param("queryEmbedding") String queryEmbedding, @Param("embeddingModel") String embeddingModel,
            @Param("limit") int limit);
}
