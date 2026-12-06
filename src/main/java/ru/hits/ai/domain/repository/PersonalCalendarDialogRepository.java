package ru.hits.ai.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.domain.entity.calendar.PersonalCalendarDialog;

public interface PersonalCalendarDialogRepository extends JpaRepository<PersonalCalendarDialog, String> {
}
