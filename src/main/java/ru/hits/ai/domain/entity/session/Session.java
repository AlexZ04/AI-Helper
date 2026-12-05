package ru.hits.ai.domain.entity.session;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;
import java.util.UUID;

/**
 * Представляет диалог с названием, выбранной моделью и временем последней активности.
 */
@Entity
@DynamicUpdate
@Table(name = "sessions")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class Session {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String title;

    @Column(length = 64)
    private String modelAlias;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;
}
