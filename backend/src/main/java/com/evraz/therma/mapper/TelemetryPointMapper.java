package com.evraz.therma.mapper;

import com.evraz.therma.dto.TelemetryPoint;
import com.evraz.therma.dto.TelemetryRecord;
import org.springframework.stereotype.Component;

/**
 * Преобразование доменной {@link TelemetryRecord} в REST/STOMP-контракт {@link TelemetryPoint}
 * Производные {@code bfGasFlow}/{@code natGasFlow} уже рассчитаны
 * репозиторием из {@code mixed_gas_flow} и {@code enrichment_ng_pct}.
 */
@Component
public class TelemetryPointMapper {

    public TelemetryPoint toPoint(TelemetryRecord r) {
        if (r == null) {
            return null;
        }
        return new TelemetryPoint(
                r.getCowperId(),
                r.getRecordedAt(),
                r.getPhase(),
                r.getBlastFlow(),
                r.getColdBlastTemp(),
                r.getHotBlastSetpoint(),
                r.getHotBlastTemp(),
                r.getMixingColdShare(),
                r.getStoveOutletTemp(),
                r.getMixedGasFlow(),
                r.getBfGasFlow(),
                r.getNatGasFlow(),
                r.getGasCalorific(),
                r.getEnrichmentNg(),
                r.getGasPressure(),
                resolveCombustionAirFlow(r),
                r.getAirGasRatio(),
                r.getDomeTemp(),
                r.getWasteGasTemp(),
                r.getFlueO2(),
                r.getFlueCO()
        );
    }

    private static Double resolveCombustionAirFlow(TelemetryRecord r) {
        return r.getCombustionAirFlow() != null ? r.getCombustionAirFlow() : r.getAirFlow();
    }
}
