package ru.hits.ai.application.models.scheduler;

import lombok.Data;

@Data
public class ReminderPatch {

    private String scheduleType;
    private String contentType;
    private String title;
    private String text;
    private String prompt;
    private String timezone;
    private String scheduledAt;
    private String localTime;
    private String dayOfWeek;
    private String cronExpression;
}
