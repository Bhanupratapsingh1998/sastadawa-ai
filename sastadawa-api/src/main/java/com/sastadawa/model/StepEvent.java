package com.sastadawa.model;

/**
 * One live processing update sent to the browser over SSE.
 * status: running | done | error. data: optional payload (step 1 carries the extracted medicines JSON).
 */
public record StepEvent(int index, String title, String status, String detail, long durationMs, long time, String data) {
    public static StepEvent running(int index, String title, String detail) {
        return new StepEvent(index, title, "running", detail, 0, System.currentTimeMillis(), null);
    }

    public static StepEvent done(int index, String title, String detail, long durationMs) {
        return new StepEvent(index, title, "done", detail, durationMs, System.currentTimeMillis(), null);
    }

    public static StepEvent error(int index, String title, String detail) {
        return new StepEvent(index, title, "error", detail, 0, System.currentTimeMillis(), null);
    }

    public StepEvent withData(String data) {
        return new StepEvent(index, title, status, detail, durationMs, time, data);
    }
}
