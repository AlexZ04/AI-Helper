package ru.hits.ai.domain.entity.telegramlogin;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.Instant;

@Entity
@Table(name = "telegram_login_attempts")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class TelegramLoginAttempt {

    @Id
    private Long userId;

    @Column(nullable = false)
    private int attempts = 1;

    @Column(nullable = false)
    private Instant expiresAt;

    public boolean isAttemptCounted(Instant currentTime, int maxAllowedAttempts, int loginWindowSeconds) {
        if (!expiresAt.isAfter(currentTime)) {
            expiresAt = currentTime.plusSeconds(loginWindowSeconds);
            attempts = 0;
        }

        if (attempts >= maxAllowedAttempts) {
            return false;
        }

        attempts++;
        return true;
    }
}
