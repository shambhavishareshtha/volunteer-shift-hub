package edu.sst.volunteershifthub.error;

import java.util.List;

public record ErrorResponse(int status, String code, String message, String correlationId,
                            List<FieldIssue> details) {
    public record FieldIssue(String field, String message) {}

    public static ErrorResponse of(int status, String code, String message) {
        return new ErrorResponse(status, code, message, CorrelationFilter.currentId(), List.of());
    }
}
