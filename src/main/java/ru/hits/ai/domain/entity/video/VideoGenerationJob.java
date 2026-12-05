package ru.hits.ai.domain.entity.video;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import ru.hits.ai.application.enums.VideoJobStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Хранит задание на создание видео и данные для доставки результата.
 */
@Entity
@Table(name = "video_generation_jobs")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class VideoGenerationJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID sessionId;

    @Column(nullable = false, updatable = false)
    private String ownerId;

    @Column(nullable = false, updatable = false)
    private long chatId;

    @Column(nullable = false, updatable = false)
    private String model;

    @Column(nullable = false, columnDefinition = "text", updatable = false)
    private String prompt;

    private String providerJobId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private VideoJobStatus status;

    @Column(nullable = false)
    private Instant nextPollAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private int deliveryAttempts;

    @Column(columnDefinition = "text")
    private String errorMessage;
}
