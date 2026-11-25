package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.domain.entity.session.ActiveSession;
import ru.hits.ai.domain.entity.session.Session;
import ru.hits.ai.domain.repository.ActiveSessionRepository;
import ru.hits.ai.domain.repository.SessionRepository;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SessionService {

    private static final String DEFAULT_TITLE = "Новый диалог";

    private final SessionRepository sessionRepository;
    private final ActiveSessionRepository activeSessionRepository;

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
