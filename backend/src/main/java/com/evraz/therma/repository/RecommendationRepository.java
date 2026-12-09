package com.evraz.therma.repository;

import com.evraz.therma.dto.ExpectedEffect;
import com.evraz.therma.dto.Priority;
import com.evraz.therma.dto.Recommendation;
import com.evraz.therma.dto.RecommendationStatus;
import com.evraz.therma.jooq.tables.records.RecommendationRecord;
import lombok.RequiredArgsConstructor;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.JSON;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;

import static com.evraz.therma.jooq.tables.OperatorAction.OPERATOR_ACTION;
import static com.evraz.therma.jooq.tables.Recommendation.RECOMMENDATION;

/**
 * История рекомендаций ({@code RECOMMENDATION}) и реакций оператора ({@code OPERATOR_ACTION}) — F.3.1.3.
 */
@Repository
@RequiredArgsConstructor
public class RecommendationRepository {

    /** Версия набора экспертных правил для аудита (F.2.4.5). */
    private static final String RULE_VERSION = "5.4";

    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    /**
     * Сохраняет рекомендации и возвращает присвоенные идентификаторы в исходном порядке.
     */
    @Transactional
    public List<Long> save(List<Recommendation> recommendations) {
        if (recommendations == null || recommendations.isEmpty()) {
            return List.of();
        }
        return recommendations.stream()
                .filter(Objects::nonNull)
                .map(this::saveOne)
                .toList();
    }

    @Transactional
    public Long save(Recommendation recommendation) {
        Objects.requireNonNull(recommendation, "recommendation");
        return saveOne(recommendation);
    }

    /**
     * История рекомендаций с фильтрацией по {@code cowperId} и/или {@code status} (F.3.1.3, F.3.2.3).
     */
    public List<Recommendation> findByFilter(String cowperId, RecommendationStatus status) {
        Condition condition = DSL.trueCondition();
        if (cowperId != null && !cowperId.isBlank()) {
            condition = condition.and(RECOMMENDATION.COWPER_ID.eq(CowperIds.normalize(cowperId)));
        }
        if (status != null) {
            condition = condition.and(RECOMMENDATION.STATUS.eq(status.name()));
        }
        return dsl.selectFrom(RECOMMENDATION)
                .where(condition)
                .orderBy(RECOMMENDATION.CREATED_AT.desc())
                .fetch(this::toDto);
    }

    /**
     * Возвращает рекомендацию по идентификатору либо {@code null}, если её нет.
     */
    public Recommendation findById(Long id) {
        if (id == null) {
            return null;
        }
        RecommendationRecord row = dsl.selectFrom(RECOMMENDATION)
                .where(RECOMMENDATION.ID.eq(id))
                .fetchOne();
        return row == null ? null : toDto(row);
    }

    /**
     * Обновляет статус рекомендации и фиксирует соответствующую реакцию оператора (F.3.1.3).
     *
     * @param id     идентификатор рекомендации
     * @param status только {@link RecommendationStatus#APPLIED} или {@link RecommendationStatus#REJECTED}
     */
    @Transactional
    public void updateStatus(Long id, RecommendationStatus status) {
        updateStatus(id, status, null, null);
    }

    /**
     * @param appliedValue фактическое значение, выставленное оператором (может быть {@code null})
     * @param comment      комментарий оператора (может быть {@code null})
     */
    @Transactional
    public void updateStatus(Long id, RecommendationStatus status, Double appliedValue, String comment) {
        Objects.requireNonNull(id, "id");
        if (status != RecommendationStatus.APPLIED && status != RecommendationStatus.REJECTED) {
            throw new IllegalArgumentException(
                    "OPERATOR_ACTION.action_type поддерживает только APPLIED/REJECTED, получено: " + status);
        }

        String cowperId = dsl.select(RECOMMENDATION.COWPER_ID)
                .from(RECOMMENDATION)
                .where(RECOMMENDATION.ID.eq(id))
                .fetchOne(RECOMMENDATION.COWPER_ID);
        if (cowperId == null) {
            throw new NoSuchElementException("Рекомендация не найдена: id=" + id);
        }

        dsl.update(RECOMMENDATION)
                .set(RECOMMENDATION.STATUS, status.name())
                .where(RECOMMENDATION.ID.eq(id))
                .execute();

        dsl.insertInto(OPERATOR_ACTION)
                .set(OPERATOR_ACTION.RECOMMENDATION_ID, id)
                .set(OPERATOR_ACTION.COWPER_ID, cowperId)
                .set(OPERATOR_ACTION.ACTION_TIME, OffsetDateTime.now(ZoneOffset.UTC))
                .set(OPERATOR_ACTION.ACTION_TYPE, status.name())
                .set(OPERATOR_ACTION.APPLIED_VALUE, appliedValue)
                .set(OPERATOR_ACTION.COMMENT, comment)
                .execute();
    }

    private Long saveOne(Recommendation rec) {
        return dsl.insertInto(RECOMMENDATION)
                .set(RECOMMENDATION.COWPER_ID, CowperIds.normalize(rec.cowperId()))
                .set(RECOMMENDATION.CREATED_AT, toOffsetDateTime(rec.createdAt()))
                .set(RECOMMENDATION.RULE_CODE, rec.ruleCode())
                .set(RECOMMENDATION.RULE_VERSION, RULE_VERSION)
                .set(RECOMMENDATION.MESSAGE, rec.message())
                .set(RECOMMENDATION.PRIORITY, rec.priority() == null ? null : rec.priority().name())
                .set(RECOMMENDATION.TARGET_PARAMETER, rec.targetParameter())
                .set(RECOMMENDATION.SUGGESTED_VALUE_MIN, rec.suggestedValueMin())
                .set(RECOMMENDATION.SUGGESTED_VALUE_MAX, rec.suggestedValueMax())
                .set(RECOMMENDATION.EXPECTED_TEMP_EFFECT, expectedTemp(rec))
                .set(RECOMMENDATION.EXPECTED_GAS_EFFECT, expectedGas(rec))
                .set(RECOMMENDATION.REASONING, toJson(rec.reasoning()))
                .set(RECOMMENDATION.STATUS,
                        (rec.status() == null ? RecommendationStatus.PENDING : rec.status()).name())
                .returning(RECOMMENDATION.ID)
                .fetchOne(RECOMMENDATION.ID);
    }

    private Recommendation toDto(RecommendationRecord row) {
        return new Recommendation(
                row.getId(),
                row.getCowperId(),
                row.getCreatedAt() == null ? null : row.getCreatedAt().toInstant(),
                row.getRuleCode(),
                row.getMessage(),
                row.getPriority() == null ? null : Priority.valueOf(row.getPriority()),
                row.getStatus() == null ? null : RecommendationStatus.valueOf(row.getStatus()),
                new ExpectedEffect(row.getExpectedTempEffect(), row.getExpectedGasEffect()),
                fromJson(row.getReasoning()),
                row.getTargetParameter(),
                row.getSuggestedValueMin(),
                row.getSuggestedValueMax()
        );
    }

    private static Double expectedTemp(Recommendation rec) {
        return rec.expectedEffect() == null ? null : rec.expectedEffect().tempDelta();
    }

    private static Double expectedGas(Recommendation rec) {
        return rec.expectedEffect() == null ? null : rec.expectedEffect().gasDelta();
    }

    private JSON toJson(List<String> reasoning) {
        try {
            return JSON.valueOf(objectMapper.writeValueAsString(reasoning == null ? List.of() : reasoning));
        } catch (JacksonException e) {
            throw new IllegalStateException("Не удалось сериализовать reasoning рекомендации в JSON", e);
        }
    }

    private List<String> fromJson(JSON json) {
        if (json == null || json.data() == null || json.data().isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json.data(), new TypeReference<List<String>>() {
            });
        } catch (JacksonException e) {
            return List.of();
        }
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        if (instant == null) {
            return null;
        }
        return instant.atOffset(ZoneOffset.UTC);
    }
}
