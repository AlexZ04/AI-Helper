package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.AiModel;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.domain.entity.session.ActiveSession;
import ru.hits.ai.domain.entity.session.Session;
import ru.hits.ai.domain.repository.ActiveSessionRepository;
import ru.hits.ai.domain.repository.SessionRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Управляет диалогами, активной сессией каждого интерфейса и выбором модели.
 */
@Service
@RequiredArgsConstructor
public class SessionService {

    private static final String DEFAULT_TITLE = "Новый диалог";

    private final SessionRepository sessionRepository;
    private final ActiveSessionRepository activeSessionRepository;

    @Value("${ai-helper.litellm.model}")
    private String defaultModel;

    @Transactional
    public UUID getOrCreateActiveSession(SessionPlatform platform, String platformUserId) {
        ActiveSession activeSession = findActiveSelection(platform, platformUserId);

        if (activeSession.getSession() == null) {
            activeSession.setSession(createNewSession());
            activeSessionRepository.save(activeSession);
        }

        return activeSession.getSession()
                .getId();
    }

    @Transactional
    public void startNewSession(SessionPlatform platform, String platformUserId) {
        Session session = createNewSession();
        activeSessionRepository.save(findActiveSelection(platform, platformUserId)
                .setSession(session));
    }

    @Transactional
    public Optional<Session> activateLatestSession(SessionPlatform platform, String platformUserId) {
        return sessionRepository.findAllByOrderByUpdatedAtDescIdAsc(PageRequest.of(0, 1)).getContent()
                .stream().findFirst()
                .map(latest -> {
                    activeSessionRepository.save(findActiveSelection(platform, platformUserId).setSession(latest));
                    return latest;
                });
    }

    @Transactional(readOnly = true)
    public Slice<Session> findSessionsByRecentActivity(int pageNumber, int pageSize) {
        return sessionRepository.findAllByOrderByUpdatedAtDescIdAsc(PageRequest.of(pageNumber, pageSize));
    }

    @Transactional(readOnly = true)
    public Slice<Session> findSessionsByTitle(String title, int pageNumber, int pageSize) {
        return sessionRepository.findByTitleIgnoreCaseOrderByCreatedAtDescIdAsc(title, PageRequest.of(pageNumber, pageSize));
    }

    @Transactional(readOnly = true)
    public Optional<String> findSessionTitle(UUID sessionId) {
        return sessionRepository.findById(sessionId).map(Session::getTitle);
    }

    @Transactional(readOnly = true)
    public Optional<Session> findActiveSession(SessionPlatform platform, String platformUserId) {
        return activeSessionRepository.findByPlatformAndPlatformUserId(platform, platformUserId)
                .map(ActiveSession::getSession);
    }

    @Transactional
    public Optional<Session> activateSession(SessionPlatform platform, String platformUserId, UUID sessionId) {
        Optional<Session> session = sessionRepository.findById(sessionId);
        session.ifPresent(target -> activeSessionRepository.save(findActiveSelection(platform, platformUserId)
                .setSession(target)));
        return session;
    }

    @Transactional
    public void updateTitleIfDefault(UUID sessionId, String title) {
        sessionRepository.findLockedById(sessionId)
                .filter(session -> DEFAULT_TITLE.equals(session.getTitle()))
                .ifPresent(session -> session.setTitle(title));
    }

    @Transactional(readOnly = true)
    public String findActiveModel(SessionPlatform platform, String platformUserId) {
        return findActiveSession(platform, platformUserId)
                .map(this::resolveModel)
                .orElse(defaultModel);
    }

    @Transactional
    public void selectModel(SessionPlatform platform, String platformUserId, AiModel model) {
        UUID sessionId = getOrCreateActiveSession(platform, platformUserId);
        sessionRepository.findLockedById(sessionId).orElseThrow().setModelAlias(model.getAlias());
    }

    public String resolveModel(Session session) {
        return session.getModelAlias() == null ? defaultModel : session.getModelAlias();
    }

    private ActiveSession findActiveSelection(SessionPlatform platform, String platformUserId) {
        return activeSessionRepository.findByPlatformAndPlatformUserId(platform, platformUserId)
                .orElseGet(() -> new ActiveSession()
                        .setPlatform(platform)
                        .setPlatformUserId(platformUserId));
    }

    private Session createNewSession() {
        Instant currentTime = Instant.now();
        return sessionRepository.save(new Session()
                .setTitle(DEFAULT_TITLE)
                .setCreatedAt(currentTime)
                .setUpdatedAt(currentTime));
    }
}
