package com.evraz.therma.websocket;

import com.evraz.therma.dto.Cowper;
import com.evraz.therma.dto.Recommendation;
import com.evraz.therma.dto.RecommendationStatus;
import com.evraz.therma.dto.SystemStatus;
import com.evraz.therma.dto.SystemStatusMessage;
import com.evraz.therma.dto.TelemetryRecord;
import com.evraz.therma.mapper.TelemetryPointMapper;
import com.evraz.therma.repository.CowperRepository;
import com.evraz.therma.repository.RecommendationRepository;
import com.evraz.therma.repository.TelemetryRepository;
import com.evraz.therma.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Трансляция состояния БД в STOMP-топики {@code /topic/*} (F.3.3.1–F.3.3.3).
 *
 * <p>Компонент периодически (по умолчанию раз в секунду для телеметрии) забирает
 * из хранилища новые данные и рассылает их подписчикам. Такой «поллер» не зависит
 * от конкретного источника данных (симулятор, CSV-сидер, внешний producer) и не
 * требует правок замороженных классов ядра.
 *
 * <ul>
 *   <li>{@link #streamTelemetry()} — последнюю точку каждого ВН, если она новее уже отданной;</li>
 *   <li>{@link #streamRecommendations()} — новые {@code PENDING}-рекомендации;</li>
 *   <li>{@link #streamSystemStatus()} — смену статуса экспертного ядра.</li>
 * </ul>
 *
 * <p>Отключается свойством {@code therma.realtime.enabled=false}.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "therma.realtime", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RealtimeStreamService {

    private static final Logger log = LoggerFactory.getLogger(RealtimeStreamService.class);

    private final CowperRepository cowperRepository;
    private final TelemetryRepository telemetryRepository;
    private final RecommendationRepository recommendationRepository;
    private final RecommendationService recommendationService;
    private final TelemetryPointMapper telemetryPointMapper;
    private final RealtimePublisher publisher;

    private final Map<String, Instant> lastPublishedTelemetryAt = new ConcurrentHashMap<>();
    private final Set<Long> publishedRecommendationIds = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean recommendationsPrimed = new AtomicBoolean(false);
    private final AtomicReference<SystemStatus> lastPublishedStatus = new AtomicReference<>();

    @Scheduled(fixedDelayString = "${therma.realtime.telemetry-interval-ms:1000}")
    public void streamTelemetry() {
        for (Cowper cowper : cowperRepository.findAll()) {
            TelemetryRecord latest = telemetryRepository.findLatest(cowper.id());
            if (latest == null || latest.getRecordedAt() == null) {
                continue;
            }
            Instant previous = lastPublishedTelemetryAt.get(cowper.id());
            if (previous == null || latest.getRecordedAt().isAfter(previous)) {
                publisher.publishTelemetry(telemetryPointMapper.toPoint(latest));
                lastPublishedTelemetryAt.put(cowper.id(), latest.getRecordedAt());
            }
        }
    }

    @Scheduled(fixedDelayString = "${therma.realtime.recommendation-interval-ms:2000}")
    public void streamRecommendations() {
        List<Recommendation> pending = recommendationRepository.findByFilter(null, RecommendationStatus.PENDING);
        if (!recommendationsPrimed.get()) {

            pending.stream().map(Recommendation::id).filter(java.util.Objects::nonNull)
                    .forEach(publishedRecommendationIds::add);
            recommendationsPrimed.set(true);
            return;
        }
        pending.stream()
                .filter(rec -> rec.id() != null && publishedRecommendationIds.add(rec.id()))
                .forEach(publisher::publishRecommendation);
    }

    @Scheduled(fixedDelayString = "${therma.realtime.status-interval-ms:2000}")
    public void streamSystemStatus() {
        SystemStatus current = recommendationService.getSystemStatus();
        SystemStatus previous = lastPublishedStatus.getAndSet(current);
        if (previous != current) {
            log.info("Смена статуса экспертного ядра: {} -> {}", previous, current);
            publisher.publishSystemStatus(SystemStatusMessage.of(current, Instant.now()));
        }
    }
}
