package ru.hits.ai.domain.entity.calendar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "personal_calendar_connections")
@Getter
@Setter
public class PersonalCalendarConnection {

    @Id
    @Column(length = 128)
    private String subject;

    @Column(nullable = false, columnDefinition = "text")
    private String refreshTokenCiphertext;

    @Column(columnDefinition = "text")
    private String accessTokenCiphertext;

    private Instant accessTokenExpiresAt;

    @Column(nullable = false)
    private Instant updatedAt;
}
