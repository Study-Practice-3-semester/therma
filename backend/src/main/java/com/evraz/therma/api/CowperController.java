package com.evraz.therma.api;

import com.evraz.therma.dto.ControlCommand;
import com.evraz.therma.dto.Cowper;
import com.evraz.therma.dto.Phase;
import com.evraz.therma.dto.TelemetryRecord;
import com.evraz.therma.repository.CowperIds;
import com.evraz.therma.repository.CowperRepository;
import com.evraz.therma.repository.TelemetryRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Список воздухонагревателей (F.3.2.1) и приём управляющих воздействий из
 * {@code ControlsPanel} (F.3.2.6). Данные берутся из БД {@code COWPER};
 * статус обогащается фазой последней точки телеметрии.
 */
@RestController
@RequestMapping("/api/v1")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
public class CowperController {

    private static final Logger log = LoggerFactory.getLogger(CowperController.class);

    private final CowperRepository cowperRepository;
    private final TelemetryRepository telemetryRepository;

    @GetMapping("/cowpers")
    public List<Cowper> getCowpers() {
        return cowperRepository.findAll().stream()
                .map(this::withCurrentPhase)
                .toList();
    }

    /**
     * Приём управляющих воздействий оператора. Значения принимаются и фиксируются в логе;
     * фактическое их применение к симулятору — задача модуля {@code simulator/}.
     */
    @PostMapping("/cowpers/{id}/controls")
    public Map<String, Object> submitControls(
            @PathVariable String id,
            @RequestBody(required = false) ControlCommand command
    ) {
        String cowperId = CowperIds.normalize(id);
        if (!cowperRepository.exists(cowperId)) {
            throw new NoSuchElementException("Воздухонагреватель не найден: " + id);
        }
        log.info("Управляющее воздействие ВН {}: mixedGasFlow={}, alpha={}, airGasRatio={}",
                cowperId,
                command == null ? null : command.mixedGasFlow(),
                command == null ? null : command.alpha(),
                command == null ? null : command.airGasRatio());
        return Map.of("cowperId", cowperId, "accepted", true);
    }

    private Cowper withCurrentPhase(Cowper cowper) {
        TelemetryRecord latest = telemetryRepository.findLatest(cowper.id());
        Phase phase = latest == null ? null : latest.getPhase();
        if (phase == null) {
            return cowper;
        }
        return new Cowper(cowper.id(), cowper.name(), phase.name());
    }
}
