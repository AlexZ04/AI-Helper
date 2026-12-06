package ru.hits.ai.domain.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import ru.hits.ai.domain.entity.calendar.PersonalCalendarAuthorization;

import java.util.Optional;

public interface PersonalCalendarAuthorizationRepository extends JpaRepository<PersonalCalendarAuthorization, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PersonalCalendarAuthorization> findLockedBySubject(String subject);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PersonalCalendarAuthorization> findLockedByStateHash(String stateHash);
}
