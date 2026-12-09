package com.evraz.therma.api;

import com.evraz.therma.dto.SystemStatus;
import com.evraz.therma.dto.SystemStatusMessage;
import com.evraz.therma.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Текущее состояние экспертного ядра (F.3.2.4): {@code ACTIVE} / {@code INSUFFICIENT_DATA}.
 */
@RestController
@RequestMapping("/api/v1")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
public class SystemController {

    private final RecommendationService recommendationService;

    @GetMapping("/system/status")
    public SystemStatusMessage getStatus() {
        SystemStatus status = recommendationService.getSystemStatus();
        return SystemStatusMessage.of(status, Instant.now());
    }
}
