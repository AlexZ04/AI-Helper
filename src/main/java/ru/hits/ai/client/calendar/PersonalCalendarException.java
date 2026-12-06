package ru.hits.ai.client.calendar;

public class PersonalCalendarException extends RuntimeException {

    private final boolean resultUnknown;

    public PersonalCalendarException(String message) {
        this(message, false);
    }

    public PersonalCalendarException(String message, boolean resultUnknown) {
        super(message);
        this.resultUnknown = resultUnknown;
    }

    public boolean isResultUnknown() {
        return resultUnknown;
    }
}
