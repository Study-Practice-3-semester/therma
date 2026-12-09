package com.evraz.therma.websocket;

import com.evraz.therma.dto.Recommendation;
import com.evraz.therma.dto.SystemStatusMessage;
import com.evraz.therma.dto.TelemetryPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * Рассылка событий в STOMP-топики {@code /topic/*} (F.3.3.1–F.3.3.3).
 * Единая точка публикации, чтобы контроллеры/шедулеры не знали деталей брокера.
 */
@Service
@RequiredArgsConstructor
public class RealtimePublisher {

    public static final String TELEMETRY_TOPIC = "/topic/telemetry";
    public static final String RECOMMENDATIONS_TOPIC = "/topic/recommendations";
    public static final String SYSTEM_STATUS_TOPIC = "/topic/system-status";

    private final SimpMessagingTemplate messagingTemplate;

    /** Новый срез телеметрии (F.3.3.1). */
    public void publishTelemetry(TelemetryPoint point) {
        if (point != null) {
            messagingTemplate.convertAndSend(TELEMETRY_TOPIC, point);
        }
    }

    /** Новый алерт экспертного ядра со статусом {@code PENDING} (F.3.3.2). */
    public void publishRecommendation(Recommendation recommendation) {
        if (recommendation != null) {
            messagingTemplate.convertAndSend(RECOMMENDATIONS_TOPIC, recommendation);
        }
    }

    /** Смена статуса ядра (F.3.3.3). */
    public void publishSystemStatus(SystemStatusMessage status) {
        if (status != null) {
            messagingTemplate.convertAndSend(SYSTEM_STATUS_TOPIC, status);
        }
    }
}
