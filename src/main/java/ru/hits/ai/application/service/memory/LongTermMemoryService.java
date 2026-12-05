package ru.hits.ai.application.service.memory;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.enums.MemoryStatus;
import ru.hits.ai.application.models.memory.MemoryItem;
import ru.hits.ai.application.models.memory.MemoryResult;
import ru.hits.ai.domain.entity.memory.Memory;
import ru.hits.ai.domain.repository.MemoryRepository;
import ru.hits.ai.client.litellm.LiteLlmClient;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;

/**
 * Управляет долговременными записями и ищет похожие факты с помощью векторного поиска.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class LongTermMemoryService {

    private final MemoryRepository repository;
    private final LiteLlmClient client;
    private final MemorySettings settings;
    private final MemoryContentPolicy contentPolicy;

    public MemoryResult save(UUID sessionId, String content, boolean allowRelated) {
        return prepareMemory(content, (text, embedding) -> saveMemory(sessionId, text, embedding, allowRelated));
    }

    public MemoryResult search(String query, Integer limit) {
        MemoryStatus validation = validateContent(query);
        if (validation != null) {
            return MemoryResult.createMemoryResultWithStatus(validation);
        }
        if (limit != null && limit < 1) {
            return MemoryResult.createMemoryResultWithStatus(MemoryStatus.INVALID_ARGUMENTS);
        }

        return embed(query.strip())
                .map(vector -> findSimilar(vector, settings.getMinSearchSimilarity(), resultLimit(limit)))
                .map(items -> new MemoryResult(MemoryStatus.RESULTS, items, null))
                .orElseGet(() -> MemoryResult.createMemoryResultWithStatus(MemoryStatus.EMBEDDING_UNAVAILABLE));
    }

    public MemoryResult list(int page, Integer limit) {
        if (page < 0 || page > 10000 || (limit != null && limit < 1)) {
            return MemoryResult.createMemoryResultWithStatus(MemoryStatus.INVALID_ARGUMENTS);
        }

        Slice<Memory> memories = repository.findAllByOrderByUpdatedAtDescIdAsc(PageRequest.of(page, resultLimit(limit)));
        List<MemoryItem> items = memories.getContent()
                .stream()
                .map(this::toItem)
                .toList();
        return new MemoryResult(MemoryStatus.RESULTS, items, memories.hasNext());
    }

    public MemoryResult update(UUID sessionId, UUID id, String content) {
        return prepareMemory(content, (text, embedding) -> updateMemory(sessionId, id, text, embedding));
    }

    public MemoryResult get(UUID id) {
        if (id == null) {
            return MemoryResult.createMemoryResultWithStatus(MemoryStatus.INVALID_ARGUMENTS);
        }
        return repository.findById(id)
                .map(memory -> result(MemoryStatus.RESULTS, memory))
                .orElseGet(() -> MemoryResult.createMemoryResultWithStatus(MemoryStatus.NOT_FOUND));
    }

    public MemoryResult delete(UUID id) {
        if (!repository.tryLockWrites()) {
            return MemoryResult.createMemoryResultWithStatus(MemoryStatus.BUSY);
        }

        Optional<Memory> existing = repository.findById(id);
        if (existing.isEmpty()) {
            return MemoryResult.createMemoryResultWithStatus(MemoryStatus.NOT_FOUND);
        }

        repository.delete(existing.get());
        return MemoryResult.createMemoryResultWithStatus(MemoryStatus.DELETED);
    }

    private MemoryResult prepareMemory(String content, BiFunction<String, float[], MemoryResult> operation) {
        MemoryStatus validation = validateContent(content);
        if (validation != null) {
            return MemoryResult.createMemoryResultWithStatus(validation);
        }

        String text = content.strip();
        Optional<Memory> duplicate = repository.findFirstByContentIgnoreCase(text);
        if (duplicate.isPresent()) {
            return result(MemoryStatus.ALREADY_EXISTS, duplicate.get());
        }

        Optional<float[]> embedding = embed(text);
        if (embedding.isEmpty()) {
            return MemoryResult.createMemoryResultWithStatus(MemoryStatus.EMBEDDING_UNAVAILABLE);
        }

        if (!repository.tryLockWrites()) {
            return MemoryResult.createMemoryResultWithStatus(MemoryStatus.BUSY);
        }

        return operation.apply(text, embedding.get());
    }

    private MemoryResult saveMemory(UUID sessionId, String text, float[] embedding, boolean allowRelated) {
        Optional<Memory> duplicate = repository.findFirstByContentIgnoreCase(text);
        if (duplicate.isPresent()) {
            return result(MemoryStatus.ALREADY_EXISTS, duplicate.get());
        }

        if (!allowRelated) {
            List<MemoryItem> similar = findSimilar(embedding, settings.getRelatedSimilarity(), resultLimit(null));
            if (!similar.isEmpty()) {
                return new MemoryResult(MemoryStatus.POSSIBLE_CONFLICT, similar, null);
            }
        }

        Instant now = Instant.now();
        Memory memory = new Memory().setContent(text).setEmbedding(embedding)
                .setEmbeddingModel(settings.getEmbeddingModelId()).setSourceSessionId(sessionId)
                .setCreatedAt(now).setUpdatedAt(now);
        return result(MemoryStatus.SAVED, repository.save(memory));
    }

    private MemoryResult updateMemory(UUID sessionId, UUID id, String text, float[] embedding) {
        Optional<Memory> existing = repository.findById(id);
        if (existing.isEmpty()) {
            return MemoryResult.createMemoryResultWithStatus(MemoryStatus.NOT_FOUND);
        }
        Optional<Memory> duplicate = repository.findFirstByContentIgnoreCase(text);
        if (duplicate.isPresent()) {
            return result(MemoryStatus.ALREADY_EXISTS, duplicate.get());
        }

        Memory memory = existing.get();
        memory.setContent(text).setEmbedding(embedding).setEmbeddingModel(settings.getEmbeddingModelId())
                .setSourceSessionId(sessionId).setUpdatedAt(Instant.now());
        return result(MemoryStatus.UPDATED, memory);
    }

    private MemoryStatus validateContent(String content) {
        if (!StringUtils.hasText(content) || content.strip().length() > settings.getMaxContentLength()
                || content.indexOf(0) >= 0) {
            return MemoryStatus.INVALID_ARGUMENTS;
        }
        return contentPolicy.containsSecret(content) ? MemoryStatus.SENSITIVE_DATA : null;
    }

    private Optional<float[]> embed(String text) {
        return client.embedInput(settings.getEmbeddingModel(), text).filter(this::isValidEmbedding);
    }

    private boolean isValidEmbedding(float[] embedding) {
        if (embedding.length != Memory.EMBEDDING_DIMENSIONS) {
            return false;
        }

        boolean hasMagnitude = false;
        for (float value : embedding) {
            if (!Float.isFinite(value)) {
                return false;
            }
            hasMagnitude |= value != 0;
        }
        return hasMagnitude;
    }

    private List<MemoryItem> findSimilar(float[] vector, double minSimilarity, int limit) {
        return repository.findSimilarVectors(settings.getEmbeddingModelId(), vector, 1 - minSimilarity, PageRequest.ofSize(limit));
    }

    private int resultLimit(Integer requested) {
        return Math.min(requested == null ? settings.getDefaultResultLimit() : requested, settings.getMaxResultLimit());
    }

    private MemoryResult result(MemoryStatus status, Memory memory) {
        return new MemoryResult(status, List.of(toItem(memory)), null);
    }

    private MemoryItem toItem(Memory memory) {
        return new MemoryItem(memory.getId(), memory.getContent(), null);
    }
}
