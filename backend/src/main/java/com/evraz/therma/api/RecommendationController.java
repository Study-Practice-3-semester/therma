package com.evraz.therma.api;

import com.evraz.therma.dto.Recommendation;
import com.evraz.therma.dto.RecommendationStatus;
import com.evraz.therma.repository.RecommendationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * История алертов и реакции оператора (F.3.2.3): просмотр, применение и отклонение.
 * Все операции пишутся в {@code RECOMMENDATION} / {@code OPERATOR_ACTION}.
 */
@RestController
@RequestMapping("/api/v1")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationRepository recommendationRepository;

    @GetMapping("/recommendations")
    public List<Recommendation> getRecommendations(
            @RequestParam(required = false) String cowperId,
            @RequestParam(required = false) RecommendationStatus status
    ) {
        return recommendationRepository.findByFilter(cowperId, status);
    }

    @PostMapping("/recommendations/{id}/apply")
    public Recommendation apply(
            @PathVariable Long id,
            @RequestBody(required = false) OperatorDecision decision
    ) {
        recommendationRepository.updateStatus(
                id,
                RecommendationStatus.APPLIED,
                decision == null ? null : decision.appliedValue(),
                decision == null ? null : decision.comment()
        );
        return recommendationRepository.findById(id);
    }

    @PostMapping("/recommendations/{id}/reject")
    public Recommendation reject(
            @PathVariable Long id,
            @RequestBody(required = false) OperatorDecision decision
    ) {
        recommendationRepository.updateStatus(
                id,
                RecommendationStatus.REJECTED,
                null,
                decision == null ? null : decision.comment()
        );
        return recommendationRepository.findById(id);
    }

    /**
     * Тело запроса реакции оператора. Для {@code /reject} тело необязательно.
     */
    public record OperatorDecision(Double appliedValue, String comment) {}
}
