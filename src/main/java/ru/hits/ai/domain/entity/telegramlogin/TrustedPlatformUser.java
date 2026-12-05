package ru.hits.ai.domain.entity.telegramlogin;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ru.hits.ai.application.enums.SessionPlatform;

import java.time.Instant;
import java.util.UUID;

/**
 * Хранит идентификатор пользователя, которому разрешён доступ к агенту.
 */
@Entity
@Table(name = "trusted_platform_users")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class TrustedPlatformUser {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false)
    private SessionPlatform platform;

    @Column(nullable = false)
    private String platformUserId;

    @Column(nullable = false, insertable = false, updatable = false)
    private Instant loggedInAt;

    private Instant cliVerifiedAt;

}
