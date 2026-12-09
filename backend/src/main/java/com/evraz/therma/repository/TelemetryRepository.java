package com.evraz.therma.repository;

import com.evraz.therma.dto.Phase;
import com.evraz.therma.dto.TelemetryRecord;
import com.evraz.therma.jooq.tables.records.TelemetryLogRecord;
import lombok.RequiredArgsConstructor;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Query;
import org.jooq.impl.DSL;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import static com.evraz.therma.jooq.tables.TelemetryLog.TELEMETRY_LOG;

/**
 * Доступ к таблице {@code TELEMETRY_LOG} через сгенерированные jOOQ-таблицы.
 *
 * <p>Батчевая запись асинхронна (F.3.1.1), выборка истории — синхронна (F.3.1.2).
 * Идентификатор каупера нормализуется к каноническому виду {@code VN-n} (AGENTS.md §3.1).
 */
@Repository
@RequiredArgsConstructor
public class TelemetryRepository {

    private final DSLContext dsl;

    /**
     * Асинхронная батчевая запись точек телеметрии (F.3.1.1).
     * Возвращает {@link CompletableFuture}, который завершается по факту записи батча.
     */
    @Async("telemetryWriteExecutor")
    @Transactional
    public CompletableFuture<Void> insertBatch(List<TelemetryRecord> records) {
        doInsertBatch(records);
        return CompletableFuture.completedFuture(null);
    }

    /**
     * Синхронная запись батча (удобно для сидеров и тестов).
     */
    @Transactional
    public void insertBatchBlocking(List<TelemetryRecord> records) {
        doInsertBatch(records);
    }

    private void doInsertBatch(List<TelemetryRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Query> inserts = records.stream()
                .filter(Objects::nonNull)
                .map(this::toInsert)
                .toList();
        if (!inserts.isEmpty()) {
            dsl.batch(inserts).execute();
        }
    }

    /**
     * История телеметрии с фильтрацией по {@code cowperId} и интервалу времени (F.3.1.2).
     * Любой из фильтров может быть {@code null} — тогда он не применяется.
     */
    public List<TelemetryRecord> findHistory(String cowperId, Instant from, Instant to) {
        Condition condition = DSL.trueCondition();
        if (cowperId != null && !cowperId.isBlank()) {
            condition = condition.and(TELEMETRY_LOG.COWPER_ID.eq(CowperIds.normalize(cowperId)));
        }
        if (from != null) {
            condition = condition.and(TELEMETRY_LOG.RECORDED_AT.ge(from.atOffset(ZoneOffset.UTC)));
        }
        if (to != null) {
            condition = condition.and(TELEMETRY_LOG.RECORDED_AT.le(to.atOffset(ZoneOffset.UTC)));
        }
        return dsl.selectFrom(TELEMETRY_LOG)
                .where(condition)
                .orderBy(TELEMETRY_LOG.RECORDED_AT.asc())
                .fetch(this::toRecord);
    }

    public List<TelemetryRecord> findHistory(String cowperId) {
        return findHistory(cowperId, null, null);
    }

    /**
     * Последняя по времени точка телеметрии каупера (для стрима {@code /topic/telemetry}
     * и вычисления текущей фазы в {@code GET /cowpers}). Может вернуть {@code null}.
     */
    public TelemetryRecord findLatest(String cowperId) {
        if (cowperId == null || cowperId.isBlank()) {
            return null;
        }
        return dsl.selectFrom(TELEMETRY_LOG)
                .where(TELEMETRY_LOG.COWPER_ID.eq(CowperIds.normalize(cowperId)))
                .orderBy(TELEMETRY_LOG.RECORDED_AT.desc())
                .limit(1)
                .fetchOne(this::toRecord);
    }

    private Query toInsert(TelemetryRecord r) {
        Double mixedGasFlow = resolveMixedGasFlow(r);
        Double combustionAirFlow = r.getCombustionAirFlow() != null
                ? r.getCombustionAirFlow()
                : r.getAirFlow();
        return dsl.insertInto(TELEMETRY_LOG)
                .set(TELEMETRY_LOG.COWPER_ID, CowperIds.normalize(r.getCowperId()))
                .set(TELEMETRY_LOG.RECORDED_AT, toOffsetDateTime(r.getRecordedAt()))
                .set(TELEMETRY_LOG.PHASE, r.getPhase() == null ? null : r.getPhase().name())
                .set(TELEMETRY_LOG.BLAST_FLOW, r.getBlastFlow())
                .set(TELEMETRY_LOG.COLD_BLAST_TEMP, r.getColdBlastTemp())
                .set(TELEMETRY_LOG.HOT_BLAST_SETPOINT, r.getHotBlastSetpoint())
                .set(TELEMETRY_LOG.HOT_BLAST_TEMP, r.getHotBlastTemp())
                .set(TELEMETRY_LOG.MIXING_COLD_SHARE, r.getMixingColdShare())
                .set(TELEMETRY_LOG.STOVE_OUTLET_TEMP, r.getStoveOutletTemp())
                .set(TELEMETRY_LOG.MIXED_GAS_FLOW, mixedGasFlow)
                .set(TELEMETRY_LOG.GAS_CALORIFIC, r.getGasCalorific())
                .set(TELEMETRY_LOG.ENRICHMENT_NG_PCT, r.getEnrichmentNg())
                .set(TELEMETRY_LOG.GAS_PRESSURE, r.getGasPressure())
                .set(TELEMETRY_LOG.COMBUSTION_AIR_FLOW, combustionAirFlow)
                .set(TELEMETRY_LOG.AIR_GAS_RATIO, resolveAirGasRatio(r, mixedGasFlow, combustionAirFlow))
                .set(TELEMETRY_LOG.DOME_TEMP, r.getDomeTemp())
                .set(TELEMETRY_LOG.FLUE_GAS_TEMP, r.getWasteGasTemp())
                .set(TELEMETRY_LOG.FLUE_O2_PCT, r.getFlueO2())
                .set(TELEMETRY_LOG.FLUE_CO_PPM, r.getFlueCO())
                .set(TELEMETRY_LOG.IS_VALID, Boolean.TRUE);
    }

    private TelemetryRecord toRecord(TelemetryLogRecord row) {
        TelemetryRecord record = new TelemetryRecord();
        record.setCowperId(row.getCowperId());
        record.setRecordedAt(row.getRecordedAt() == null ? null : row.getRecordedAt().toInstant());
        record.setPhase(row.getPhase() == null ? null : Phase.valueOf(row.getPhase()));
        record.setBlastFlow(row.getBlastFlow());
        record.setColdBlastTemp(row.getColdBlastTemp());
        record.setHotBlastSetpoint(row.getHotBlastSetpoint());
        record.setHotBlastTemp(row.getHotBlastTemp());
        record.setMixingColdShare(row.getMixingColdShare());
        record.setStoveOutletTemp(row.getStoveOutletTemp());
        record.setMixedGasFlow(row.getMixedGasFlow());
        record.setGasCalorific(row.getGasCalorific());
        record.setEnrichmentNg(row.getEnrichmentNgPct());
        record.setGasPressure(row.getGasPressure());
        record.setCombustionAirFlow(row.getCombustionAirFlow());
        record.setAirFlow(row.getCombustionAirFlow());
        record.setAirGasRatio(row.getAirGasRatio());
        record.setDomeTemp(row.getDomeTemp());
        record.setWasteGasTemp(row.getFlueGasTemp());
        record.setFlueO2(row.getFlueO2Pct());
        record.setFlueCO(row.getFlueCoPpm());

        // Производные расходы газа: в БД хранится только смешанный расход и доля ПГ.
        if (row.getMixedGasFlow() != null) {
            double enrichment = row.getEnrichmentNgPct() == null ? 0.0 : row.getEnrichmentNgPct();
            record.setNatGasFlow(row.getMixedGasFlow() * enrichment / 100.0);
            record.setBfGasFlow(row.getMixedGasFlow() * (1.0 - enrichment / 100.0));
        }
        return record;
    }

    private static Double resolveMixedGasFlow(TelemetryRecord r) {
        if (r.getMixedGasFlow() != null) {
            return r.getMixedGasFlow();
        }
        if (r.getBfGasFlow() != null || r.getNatGasFlow() != null) {
            double bf = r.getBfGasFlow() == null ? 0.0 : r.getBfGasFlow();
            double nat = r.getNatGasFlow() == null ? 0.0 : r.getNatGasFlow();
            return bf + nat;
        }
        return null;
    }

    private static Double resolveAirGasRatio(TelemetryRecord r, Double mixedGasFlow, Double combustionAirFlow) {
        if (r.getAirGasRatio() != null) {
            return r.getAirGasRatio();
        }
        if (combustionAirFlow != null && mixedGasFlow != null && mixedGasFlow > 0) {
            return combustionAirFlow / mixedGasFlow;
        }
        return null;
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
