package ru.hits.ai.domain.entity.session;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import ru.hits.ai.application.enums.SessionPlatform;

import java.util.UUID;

/**
 * Хранит выбор активного диалога для конкретного пользователя и интерфейса.
 */
@Entity
@Table(name = "active_sessions")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class ActiveSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, updatable = false)
    private SessionPlatform platform;

    @Column(nullable = false, updatable = false)
    private String platformUserId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private Session session;
}
