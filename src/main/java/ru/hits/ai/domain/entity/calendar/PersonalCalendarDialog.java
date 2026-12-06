package ru.hits.ai.domain.entity.calendar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Entity
@Getter
@Setter
@Table(name = "personal_calendar_dialogs")
public class PersonalCalendarDialog {

    @Id
    @Column(length = 200)
    private String id;

    @Column(nullable = false)
    private UUID sessionId;

    @Column(nullable = false, columnDefinition = "text")
    private String messagesCiphertext;
}
