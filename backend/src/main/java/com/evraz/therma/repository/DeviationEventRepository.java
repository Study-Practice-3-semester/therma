package com.evraz.therma.repository;

import com.evraz.therma.dto.DeviationEvent;
import lombok.RequiredArgsConstructor;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

import static com.evraz.therma.jooq.tables.DeviationEvent.DEVIATION_EVENT;

/**
 * Фиксация выявленных отклонений в {@code DEVIATION_EVENT} (F.3.1.3).
 */
@Repository
@RequiredArgsConstructor
public class DeviationEventRepository {

    private final DSLContext dsl;

    /**
     * Сохраняет одно отклонение и возвращает присвоенный идентификатор.
     */
    @Transactional
    public Long save(DeviationEvent event) {
        Objects.requireNonNull(event, "event");
        return dsl.insertInto(DEVIATION_EVENT)
                .set(DEVIATION_EVENT.COWPER_ID, CowperIds.normalize(event.getCowperId()))
                .set(DEVIATION_EVENT.DETECTED_AT, toOffsetDateTime(event.getTimestamp()))
                .set(DEVIATION_EVENT.PARAMETER_NAME, event.getParameterName())
                .set(DEVIATION_EVENT.ACTUAL_VALUE, event.getActualValue())
                .set(DEVIATION_EVENT.TARGET_VALUE_MIN, event.getTargetMin())
                .set(DEVIATION_EVENT.TARGET_VALUE_MAX, event.getTargetMax())
                .returning(DEVIATION_EVENT.ID)
                .fetchOne(DEVIATION_EVENT.ID);
    }

    @Transactional
    public List<Long> saveAll(List<DeviationEvent> events) {
        if (events == null || events.isEmpty()) {
            return List.of();
        }
        return events.stream()
                .filter(Objects::nonNull)
                .map(this::save)
                .toList();
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
