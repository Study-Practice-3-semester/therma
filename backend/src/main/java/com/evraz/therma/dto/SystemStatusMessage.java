package com.evraz.therma.dto;

import java.time.Instant;

/**
 * Единый payload статуса экспертного ядра для REST {@code GET /api/v1/system/status}
 * и STOMP-топика {@code /topic/system-status} (F.3.2.4, F.3.3.3).
 *
 * <p>{@code timestamp} — время события в терминах STOMP-контракта, {@code lastUpdate} —
 * то же значение в терминах {@code docs/openapi.yaml}.
 */
public record SystemStatusMessage(
    SystemStatus status,
    Instant timestamp,
    Instant lastUpdate,
    String message
) {

    public static SystemStatusMessage of(SystemStatus status, Instant timestamp) {
        return new SystemStatusMessage(status, timestamp, timestamp, messageFor(status));
    }

    private static String messageFor(SystemStatus status) {
        return switch (status) {
            case INSUFFICIENT_DATA ->
                "Отсутствует телеметрия более 10 секунд. Выдача рекомендаций приостановлена.";
            case ACTIVE -> "Экспертное ядро активно: телеметрия поступает штатно.";
        };
    }
}
