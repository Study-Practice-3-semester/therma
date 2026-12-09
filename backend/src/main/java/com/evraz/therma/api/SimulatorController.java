package com.evraz.therma.api;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Управление симуляцией (F.3.2.6). На текущем этапе backend лишь принимает команды
 * и логирует их — фактическая генерация выполняется отдельным модулем {@code simulator/}.
 */
@RestController
@RequestMapping("/api/v1/simulator")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
public class SimulatorController {

    private static final Logger log = LoggerFactory.getLogger(SimulatorController.class);

    @PostMapping("/start")
    public Map<String, Object> start(@RequestBody(required = false) StartRequest request) {
        Object scenarioId = request == null || request.scenarioId() == null
                ? "normal"
                : request.scenarioId();
        log.info("Получена команда запуска симуляции: scenarioId={}", scenarioId);
        return Map.of("started", true, "scenarioId", scenarioId);
    }

    @PostMapping("/stop")
    public Map<String, Object> stop() {
        log.info("Получена команда остановки симуляции");
        return Map.of("started", false);
    }

    public record StartRequest(Integer scenarioId) {}
}
