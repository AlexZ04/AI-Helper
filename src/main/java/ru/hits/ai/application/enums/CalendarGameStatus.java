package ru.hits.ai.application.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CalendarGameStatus {

    SCHEDULED("запланирован"),
    TENTATIVE("предварительное расписание"),
    RESCHEDULED("перенесён на указанное время"),
    POSTPONED("отложен, время требует подтверждения"),
    CANCELLED("отменён"),
    REMOVED("исчез из ленты, статус уточняется");

    private final String label;
}
