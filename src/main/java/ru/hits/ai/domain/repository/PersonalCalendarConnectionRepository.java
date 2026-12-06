package ru.hits.ai.domain.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import ru.hits.ai.domain.entity.calendar.PersonalCalendarConnection;

import java.util.Optional;

public interface PersonalCalendarConnectionRepository extends JpaRepository<PersonalCalendarConnection, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PersonalCalendarConnection> findLockedBySubject(String subject);
}
