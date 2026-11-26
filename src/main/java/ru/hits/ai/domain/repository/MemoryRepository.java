package ru.hits.ai.domain.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.hits.ai.application.models.memory.MemoryItem;
import ru.hits.ai.domain.entity.memory.Memory;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MemoryRepository extends JpaRepository<Memory, UUID> {

    Optional<Memory> findFirstByContentIgnoreCase(String content);

    Slice<Memory> findAllByOrderByUpdatedAtDescIdAsc(Pageable pageable);

    @Query("""
            select new ru.hits.ai.application.models.memory.MemoryItem(
                m.id, m.content, 1.0d - cosine_distance(m.embedding, :embedding))
            from Memory m
            where m.embeddingModel = :embeddingModel
                and cosine_distance(m.embedding, :embedding) <= :maxDistance
            order by cosine_distance(m.embedding, :embedding)
            """)
    List<MemoryItem> findSimilarVectors(String embeddingModel, float[] embedding, double maxDistance, Pageable pageable);

    @Query("select function('pg_try_advisory_xact_lock' as Boolean, 5213345910224216L)")
    boolean tryLockWrites();
}
