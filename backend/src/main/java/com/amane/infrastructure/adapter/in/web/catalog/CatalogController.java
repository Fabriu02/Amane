package com.amane.infrastructure.adapter.in.web.catalog;

import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.SeasonalSort;
import com.amane.domain.port.in.catalog.GetAnimeDetailsUseCase;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase;
import com.amane.domain.port.in.catalog.SearchAnimeUseCase;
import com.amane.domain.port.in.catalog.SearchAnimeUseCase.AnimeSearchResult;
import com.amane.domain.port.in.catalog.SearchAnimeUseCase.SearchQuery;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.AnimeDetailResponse;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.AnimeSearchPageResponse;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.CatalogFeedResponse;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.CatalogGenresResponse;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.CatalogSuggestResponse;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.CommunityTopResponse;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.SeasonalFeedResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public REST adapter for Catalog & News endpoints (F-TRK-001, F-NOT-001, ADR-003..004).
 */
@RestController
@RequestMapping("/api/v1")
public class CatalogController {

    private final SearchAnimeUseCase searchAnimeUseCase;
    private final GetAnimeDetailsUseCase getAnimeDetailsUseCase;
    private final GetTrendingAndSeasonalUseCase getTrendingAndSeasonalUseCase;

    public CatalogController(
            SearchAnimeUseCase searchAnimeUseCase,
            GetAnimeDetailsUseCase getAnimeDetailsUseCase,
            GetTrendingAndSeasonalUseCase getTrendingAndSeasonalUseCase
    ) {
        this.searchAnimeUseCase = searchAnimeUseCase;
        this.getAnimeDetailsUseCase = getAnimeDetailsUseCase;
        this.getTrendingAndSeasonalUseCase = getTrendingAndSeasonalUseCase;
    }

    @GetMapping("/animes")
    public ResponseEntity<AnimeSearchPageResponse> searchAnimes(
            @RequestParam(required = false) @Size(min = 1, max = 100) String q,
            @RequestParam(required = false) AnimeFormat format,
            @RequestParam(required = false) String genre,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        AnimeSearchResult result = searchAnimeUseCase.search(new SearchQuery(q, format, genre, page, size));
        return ResponseEntity.ok(AnimeSearchPageResponse.from(result));
    }

    @GetMapping("/animes/{animeId}")
    public ResponseEntity<AnimeDetailResponse> getAnimeById(@PathVariable UUID animeId) {
        Anime anime = getAnimeDetailsUseCase.getById(animeId);
        return ResponseEntity.ok(AnimeDetailResponse.from(anime));
    }

    @GetMapping("/catalog/trending")
    public ResponseEntity<CatalogFeedResponse> getTrendingAnimes() {
        return ResponseEntity.ok(CatalogFeedResponse.from(getTrendingAndSeasonalUseCase.getTrending()));
    }

    @GetMapping("/catalog/seasonal")
    public ResponseEntity<SeasonalFeedResponse> getSeasonalAnimes(
            @RequestParam(defaultValue = "POPULARITY") SeasonalSort sort
    ) {
        return ResponseEntity.ok(SeasonalFeedResponse.from(getTrendingAndSeasonalUseCase.getSeasonal(sort)));
    }

    @GetMapping("/catalog/suggest")
    public ResponseEntity<CatalogSuggestResponse> suggestAnimes(
            @RequestParam @NotBlank @Size(min = 1, max = 100) String q,
            @RequestParam(required = false) AnimeFormat format,
            @RequestParam(required = false) @Size(max = 64) String genre,
            @RequestParam(defaultValue = "8") @Min(1) @Max(15) int limit
    ) {
        List<Anime> items = searchAnimeUseCase.suggest(q, format, genre, limit);
        return ResponseEntity.ok(CatalogSuggestResponse.from(items));
    }

    @GetMapping("/catalog/genres")
    public ResponseEntity<CatalogGenresResponse> getCatalogGenres() {
        return ResponseEntity.ok(CatalogGenresResponse.from(searchAnimeUseCase.listAvailableGenres()));
    }

    @GetMapping("/catalog/top")
    public ResponseEntity<CommunityTopResponse> getCommunityTopAnimes(
            @RequestParam(required = false) AnimeFormat format,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit
    ) {
        return ResponseEntity.ok(CommunityTopResponse.from(
                getTrendingAndSeasonalUseCase.getCommunityTop(format, limit)
        ));
    }
}
