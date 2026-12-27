package com.amane.infrastructure.adapter.in.web.discovery;

import com.amane.domain.model.ExplanationLanguage;
import com.amane.domain.model.RelationType;
import com.amane.domain.port.in.catalog.GetSequelFeedUseCase;
import com.amane.domain.port.in.catalog.GetSequelFeedUseCase.SequelAlertPageResult;
import com.amane.domain.port.in.discovery.GetAffinityRecommendationsUseCase;
import com.amane.domain.port.in.discovery.GetAffinityRecommendationsUseCase.DiscoveryResult;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.AnimeSummaryResponse;
import com.amane.infrastructure.adapter.in.web.security.AuthenticatedUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter for Personalized Discovery (with Accept-Language ES/EN) and Multiformat Sequel Alerts
 * (F-REC-001, F-NOT-001, ADR-009).
 */
@RestController
@RequestMapping("/api/v1/me")
public class DiscoveryAndNewsController {

    private final GetAffinityRecommendationsUseCase discoveryUseCase;
    private final GetSequelFeedUseCase sequelFeedUseCase;

    public DiscoveryAndNewsController(
            GetAffinityRecommendationsUseCase discoveryUseCase,
            GetSequelFeedUseCase sequelFeedUseCase
    ) {
        this.discoveryUseCase = discoveryUseCase;
        this.sequelFeedUseCase = sequelFeedUseCase;
    }

    @GetMapping("/discovery")
    public ResponseEntity<DiscoveryResponse> getAffinityDiscovery(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "15") @Min(1) @Max(30) int limit,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage
    ) {
        ExplanationLanguage language = ExplanationLanguage.fromHeader(acceptLanguage);
        DiscoveryResult result = discoveryUseCase.getDiscovery(currentUser.userId(), limit, language);
        List<DiscoveryItemResponse> items = result.items().stream()
                .map(i -> new DiscoveryItemResponse(AnimeSummaryResponse.from(i.anime()), i.explanation()))
                .toList();
        return ResponseEntity.ok(new DiscoveryResponse(result.coldStart(), items));
    }

    @GetMapping("/news/sequels")
    public ResponseEntity<SequelAlertPageResponse> getSequelAlertsFeed(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        SequelAlertPageResult result = sequelFeedUseCase.getSequelAlerts(currentUser.userId(), page, size);
        List<SequelAlertItemResponse> content = result.content().stream()
                .map(item -> new SequelAlertItemResponse(
                        AnimeSummaryResponse.from(item.followedAnime()),
                        AnimeSummaryResponse.from(item.sequelAnime()),
                        item.relationType()
                ))
                .toList();
        return ResponseEntity.ok(new SequelAlertPageResponse(
                content, result.page(), result.size(), result.totalElements(), result.totalPages()
        ));
    }

    public record DiscoveryItemResponse(AnimeSummaryResponse anime, String explanation) {
    }

    public record DiscoveryResponse(boolean coldStart, List<DiscoveryItemResponse> items) {
    }

    public record SequelAlertItemResponse(
            AnimeSummaryResponse followedAnime,
            AnimeSummaryResponse sequelAnime,
            RelationType relationType
    ) {
    }

    public record SequelAlertPageResponse(
            List<SequelAlertItemResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
