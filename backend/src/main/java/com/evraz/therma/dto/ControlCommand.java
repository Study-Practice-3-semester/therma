package com.evraz.therma.dto;

/**
 * Управляющее воздействие оператора из {@code ControlsPanel} (F.3.2.6).
 * Формат соответствует {@code ControlsBody} фронтенда.
 */
public record ControlCommand(
    Double mixedGasFlow,
    Double alpha,
    Double airGasRatio
) {}
