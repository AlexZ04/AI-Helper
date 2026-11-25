package ru.hits.ai.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.domain.entity.telegramlogin.TelegramLoginAttempt;

import java.util.Optional;

public interface TelegramLoginAttemptRepository extends JpaRepository<TelegramLoginAttempt, Long> {

    Optional<TelegramLoginAttempt> findByUserId(long userId);
}
