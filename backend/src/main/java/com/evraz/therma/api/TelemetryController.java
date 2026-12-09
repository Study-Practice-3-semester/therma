package com.evraz.therma.api;

import com.evraz.therma.dto.TelemetryPoint;
import com.evraz.therma.mapper.TelemetryPointMapper;
import com.evraz.therma.repository.TelemetryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * История телеметрии для графиков (F.3.2.2). Выборка идёт из {@code TELEMETRY_LOG}
 * с фильтрацией по {@code cowperId} и интервалу времени.
 */
@RestController
@RequestMapping("/api/v1")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
public class TelemetryController {

    private final TelemetryRepository telemetryRepository;
    private final TelemetryPointMapper telemetryPointMapper;

    @GetMapping("/telemetry")
    public List<TelemetryPoint> getHistory(
            @RequestParam(required = false) String cowperId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "30") int limitMinutes
    ) {
        Instant fromInstant = from != null
                ? from
                : Instant.now().minus(Duration.ofMinutes(Math.max(1, limitMinutes)));
        return telemetryRepository.findHistory(cowperId, fromInstant, to).stream()
                .map(telemetryPointMapper::toPoint)
                .toList();
    }
}
