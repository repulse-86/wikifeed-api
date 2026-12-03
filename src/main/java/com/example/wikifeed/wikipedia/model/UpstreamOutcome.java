package com.example.wikifeed.wikipedia.model;

public record UpstreamOutcome(
    UpstreamStatus status,
    int httpStatus,
    String body
) {
    public boolean isSuccess() {
        return status == UpstreamStatus.SUCCESS;
    }

    public boolean isThrottled() {
        return status == UpstreamStatus.THROTTLED;
    }

    public boolean isFailed() {
        return status == UpstreamStatus.FAILED;
    }
}
