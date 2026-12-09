package com.evraz.therma.api;

import com.evraz.therma.dto.ExpectedEffect;
import com.evraz.therma.dto.Phase;
import com.evraz.therma.dto.Priority;
import com.evraz.therma.dto.Recommendation;
import com.evraz.therma.dto.RecommendationStatus;
import com.evraz.therma.dto.TelemetryRecord;
import com.evraz.therma.repository.RecommendationRepository;
import com.evraz.therma.repository.TelemetryRepository;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.List;

import static com.evraz.therma.jooq.tables.Cowper.COWPER;
import static com.evraz.therma.jooq.tables.OperatorAction.OPERATOR_ACTION;
import static com.evraz.therma.jooq.tables.Recommendation.RECOMMENDATION;
import static com.evraz.therma.jooq.tables.TelemetryLog.TELEMETRY_LOG;
import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Проверка REST-контрактов раздела 3.4 поверх реальной БД (Testcontainers).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class RestApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DSLContext dsl;

    @Autowired
    private TelemetryRepository telemetryRepository;

    @Autowired
    private RecommendationRepository recommendationRepository;

    @BeforeEach
    void resetDatabase() {
        dsl.deleteFrom(OPERATOR_ACTION).execute();
        dsl.deleteFrom(RECOMMENDATION).execute();
        dsl.deleteFrom(TELEMETRY_LOG).execute();
        dsl.deleteFrom(COWPER).execute();
        dsl.insertInto(COWPER)
                .columns(COWPER.ID, COWPER.NAME, COWPER.STATUS)
                .values("VN-1", "Воздухонагреватель №1", "HEATING")
                .execute();
    }

    @Test
    void shouldReturnCowpersFromDatabase() throws Exception {
        mockMvc.perform(get("/api/v1/cowpers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("VN-1"))
                .andExpect(jsonPath("$[0].name").value("Воздухонагреватель №1"));
    }

    @Test
    void shouldReturnTelemetryHistoryMappedToPoint() throws Exception {
        Instant now = Instant.now();
        telemetryRepository.insertBatchBlocking(List.of(record("VN-1", now)));

        mockMvc.perform(get("/api/v1/telemetry")
                        .param("cowperId", "VN-1")
                        .param("from", now.minusSeconds(60).toString())
                        .param("to", now.plusSeconds(60).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cowperId").value("VN-1"))
                .andExpect(jsonPath("$[0].phase").value("HEATING"))
                .andExpect(jsonPath("$[0].domeTemp").value(1355.0))
                .andExpect(jsonPath("$[0].mixedGasFlow").value(46000.0))
                // производные расходы газа из mixed_gas_flow и enrichment_ng_pct (AGENTS.md §3.3)
                .andExpect(jsonPath("$[0].bfGasFlow").value(closeTo(44620.0, 0.01)))
                .andExpect(jsonPath("$[0].natGasFlow").value(closeTo(1380.0, 0.01)));
    }

    @Test
    void shouldApplyAndRejectRecommendations() throws Exception {
        long id = recommendationRepository.save(recommendation("VN-1"));

        mockMvc.perform(post("/api/v1/recommendations/{id}/apply", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appliedValue\": 120.0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));

        mockMvc.perform(get("/api/v1/recommendations").param("status", "APPLIED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id));

        long rejectId = recommendationRepository.save(recommendation("VN-1"));
        mockMvc.perform(post("/api/v1/recommendations/{id}/reject", rejectId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void shouldReturnNotFoundWhenRecommendationMissing() throws Exception {
        mockMvc.perform(post("/api/v1/recommendations/{id}/apply", 999_999))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturnSystemStatus() throws Exception {
        mockMvc.perform(get("/api/v1/system/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").exists());
    }

    @Test
    void shouldAcceptControlsForKnownCowperAndRejectUnknown() throws Exception {
        mockMvc.perform(post("/api/v1/cowpers/{id}/controls", "VN-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mixedGasFlow\": 45500.0, \"alpha\": 1.05, \"airGasRatio\": 1.05}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true));

        mockMvc.perform(post("/api/v1/cowpers/{id}/controls", "VN-9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
    }

    private static TelemetryRecord record(String cowperId, Instant ts) {
        TelemetryRecord record = new TelemetryRecord();
        record.setCowperId(cowperId);
        record.setRecordedAt(ts);
        record.setPhase(Phase.HEATING);
        record.setDomeTemp(1355.0);
        record.setMixedGasFlow(46000.0);
        record.setEnrichmentNg(3.0);
        record.setCombustionAirFlow(44800.0);
        record.setGasCalorific(4.2);
        record.setWasteGasTemp(290.0);
        return record;
    }

    private static Recommendation recommendation(String cowperId) {
        return new Recommendation(
                null,
                cowperId,
                Instant.now(),
                "R1_DOME_GROWING",
                "Рост температуры купола",
                Priority.WARNING,
                RecommendationStatus.PENDING,
                new ExpectedEffect(-20.0, -500.0),
                List.of("domeTemp > 1350"),
                "air_gas_ratio",
                1.02,
                1.10
        );
    }
}
