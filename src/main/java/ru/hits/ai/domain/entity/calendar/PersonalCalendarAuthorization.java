package ru.hits.ai.domain.entity.calendar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "personal_calendar_authorizations")
@Getter
@Setter
public class PersonalCalendarAuthorization {

    @Id
    @Column(length = 128)
    private String subject;

    @Column(nullable = false, unique = true, length = 64)
    private String stateHash;

    @Column(nullable = false, columnDefinition = "text")
    private String verifierCiphertext;

    @Column(nullable = false, columnDefinition = "text")
    private String redirectUri;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant usedAt;
}
