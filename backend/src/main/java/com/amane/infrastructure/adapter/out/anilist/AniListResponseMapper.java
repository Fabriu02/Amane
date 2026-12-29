package com.amane.infrastructure.adapter.out.anilist;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.AnimeTitle;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.ExternalAnimeData.ExternalAnimeRelation;
import com.amane.domain.model.RelationType;
import com.amane.domain.model.TitleType;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Translates AniList GraphQL v2 Media JSON nodes into provider-agnostic ExternalAnimeData (ADR-001, ADR-004).
 */
public class AniListResponseMapper {

    public Optional<ExternalAnimeData> mapMedia(JsonNode media) {
        if (media == null || media.isNull() || media.isMissingNode()) {
            return Optional.empty();
        }
        if (media.path("isAdult").asBoolean(false)) {
            return Optional.empty();
        }

        Optional<AnimeFormat> formatOpt = mapFormat(textOrNull(media, "format"));
        if (formatOpt.isEmpty()) {
            return Optional.empty();
        }

        String anilistId = media.path("id").isMissingNode() || media.path("id").isNull()
                ? null
                : media.path("id").asText();
        if (anilistId == null || anilistId.isBlank()) {
            return Optional.empty();
        }

        String malId = media.path("idMal").isMissingNode() || media.path("idMal").isNull()
                ? null
                : media.path("idMal").asText();

        JsonNode titleNode = media.path("title");
        String romaji = textOrNull(titleNode, "romaji");
        String english = textOrNull(titleNode, "english");
        String nativeTitle = textOrNull(titleNode, "native");
        String canonicalTitle = firstNonBlank(romaji, english, nativeTitle);
        if (canonicalTitle == null) {
            return Optional.empty();
        }

        List<AnimeTitle> titles = buildTitles(romaji, english, nativeTitle, media.path("synonyms"));
        AiringStatus airingStatus = mapAiringStatus(textOrNull(media, "status"));
        Integer episodes = intOrNull(media, "episodes");
        if (episodes != null && episodes <= 0) {
            episodes = null;
        }
        Integer duration = intOrNull(media, "duration");
        if (duration != null && duration <= 0) {
            duration = null;
        }

        AnimeSeason season = mapSeason(textOrNull(media, "season"));
        Integer seasonYear = intOrNull(media, "seasonYear");
        LocalDate startDate = mapStartDate(media.path("startDate"));
        String coverUrl = firstNonBlank(
                textOrNull(media.path("coverImage"), "extraLarge"),
                textOrNull(media.path("coverImage"), "large")
        );
        BigDecimal globalScore = mapScore(intOrNull(media, "averageScore"));

        List<String> genres = extractStrings(media.path("genres"));
        List<String> studios = extractStudios(media.path("studios").path("edges"));
        List<ExternalAnimeRelation> relations = extractRelations(media.path("relations").path("edges"));

        return Optional.of(new ExternalAnimeData(
                anilistId,
                malId,
                canonicalTitle,
                formatOpt.get(),
                episodes,
                duration,
                airingStatus,
                season,
                seasonYear,
                startDate,
                coverUrl,
                globalScore,
                titles,
                genres,
                studios,
                relations
        ));
    }

    public Optional<AnimeFormat> mapFormat(String rawFormat) {
        if (rawFormat == null) {
            return Optional.empty();
        }
        return switch (rawFormat) {
            case "TV", "TV_SHORT" -> Optional.of(AnimeFormat.TV);
            case "MOVIE" -> Optional.of(AnimeFormat.MOVIE);
            case "OVA" -> Optional.of(AnimeFormat.OVA);
            case "ONA" -> Optional.of(AnimeFormat.ONA);
            case "SPECIAL" -> Optional.of(AnimeFormat.SPECIAL);
            default -> Optional.empty(); // MUSIC, MANGA, NOVEL, ONE_SHOT filtered out (ADR-001)
        };
    }

    public AiringStatus mapAiringStatus(String rawStatus) {
        if (rawStatus == null) {
            return AiringStatus.NOT_YET_AIRED;
        }
        return switch (rawStatus) {
            case "RELEASING", "HIATUS" -> AiringStatus.AIRING;
            case "FINISHED", "CANCELLED" -> AiringStatus.FINISHED;
            case "NOT_YET_RELEASED" -> AiringStatus.NOT_YET_AIRED;
            default -> AiringStatus.NOT_YET_AIRED;
        };
    }

    private AnimeSeason mapSeason(String rawSeason) {
        if (rawSeason == null) {
            return null;
        }
        return switch (rawSeason) {
            case "WINTER" -> AnimeSeason.WINTER;
            case "SPRING" -> AnimeSeason.SPRING;
            case "SUMMER" -> AnimeSeason.SUMMER;
            case "FALL" -> AnimeSeason.FALL;
            default -> null;
        };
    }

    private LocalDate mapStartDate(JsonNode dateNode) {
        if (dateNode == null || dateNode.isMissingNode() || dateNode.isNull()) {
            return null;
        }
        Integer year = intOrNull(dateNode, "year");
        Integer month = intOrNull(dateNode, "month");
        Integer day = intOrNull(dateNode, "day");
        if (year == null || month == null || day == null) {
            return null; // Partial dates stay null (ADR-004)
        }
        try {
            return LocalDate.of(year, month, day);
        } catch (DateTimeException ex) {
            return null;
        }
    }

    private BigDecimal mapScore(Integer averageScore100) {
        if (averageScore100 == null || averageScore100 < 0 || averageScore100 > 100) {
            return null;
        }
        return BigDecimal.valueOf(averageScore100).divide(BigDecimal.TEN, 2, RoundingMode.HALF_UP);
    }

    private List<AnimeTitle> buildTitles(String romaji, String english, String nativeTitle, JsonNode synonymsNode) {
        List<AnimeTitle> titles = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        addTitle(titles, seen, romaji, TitleType.ROMAJI, "ja-Latn");
        addTitle(titles, seen, english, TitleType.ENGLISH, "en");
        addTitle(titles, seen, nativeTitle, TitleType.NATIVE, "ja");
        if (synonymsNode != null && synonymsNode.isArray()) {
            for (JsonNode syn : synonymsNode) {
                if (syn.isTextual()) {
                    addTitle(titles, seen, syn.asText(), TitleType.SYNONYM, null);
                }
            }
        }
        return titles;
    }

    private void addTitle(List<AnimeTitle> list, Set<String> seen, String raw, TitleType type, String lang) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 300) {
            trimmed = trimmed.substring(0, 300);
        }
        String key = type.name() + "|" + trimmed;
        if (seen.add(key)) {
            list.add(new AnimeTitle(trimmed, type, lang));
        }
    }

    private List<String> extractStrings(JsonNode arrayNode) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return List.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (JsonNode node : arrayNode) {
            if (node.isTextual() && !node.asText().isBlank()) {
                result.add(node.asText().trim());
            }
        }
        return List.copyOf(result);
    }

    private List<String> extractStudios(JsonNode edgesNode) {
        if (edgesNode == null || !edgesNode.isArray()) {
            return List.of();
        }
        Set<String> mainStudios = new LinkedHashSet<>();
        Set<String> allStudios = new LinkedHashSet<>();
        for (JsonNode edge : edgesNode) {
            JsonNode studioNode = edge.path("node");
            String name = textOrNull(studioNode, "name");
            if (name != null) {
                allStudios.add(name);
                if (edge.path("isMain").asBoolean(false)) {
                    mainStudios.add(name);
                }
            }
        }
        return List.copyOf(mainStudios.isEmpty() ? allStudios : mainStudios);
    }

    private List<ExternalAnimeRelation> extractRelations(JsonNode edgesNode) {
        if (edgesNode == null || !edgesNode.isArray()) {
            return List.of();
        }
        List<ExternalAnimeRelation> relations = new ArrayList<>();
        for (JsonNode edge : edgesNode) {
            RelationType relationType = mapRelationType(textOrNull(edge, "relationType"));
            if (relationType == null) {
                continue;
            }
            JsonNode node = edge.path("node");
            if (!"ANIME".equals(textOrNull(node, "type"))) {
                continue;
            }
            if (node.path("isAdult").asBoolean(false)) {
                continue;
            }
            Optional<AnimeFormat> formatOpt = mapFormat(textOrNull(node, "format"));
            if (formatOpt.isEmpty()) {
                continue;
            }
            String relAnilistId = node.path("id").isMissingNode() || node.path("id").isNull()
                    ? null
                    : node.path("id").asText();
            JsonNode relTitleNode = node.path("title");
            String relRomaji = textOrNull(relTitleNode, "romaji");
            String relEnglish = textOrNull(relTitleNode, "english");
            String relNative = textOrNull(relTitleNode, "native");
            String relTitle = firstNonBlank(relRomaji, relEnglish, relNative);
            if (relAnilistId == null || relTitle == null) {
                continue;
            }
            String relMalId = node.path("idMal").isMissingNode() || node.path("idMal").isNull()
                    ? null
                    : node.path("idMal").asText();
            Integer relEpisodes = intOrNull(node, "episodes");
            if (relEpisodes != null && relEpisodes <= 0) {
                relEpisodes = null;
            }
            String relCoverUrl = firstNonBlank(
                    textOrNull(node.path("coverImage"), "extraLarge"),
                    textOrNull(node.path("coverImage"), "large")
            );
            relations.add(new ExternalAnimeRelation(
                    relAnilistId,
                    relMalId,
                    relTitle,
                    formatOpt.get(),
                    relEpisodes,
                    mapAiringStatus(textOrNull(node, "status")),
                    mapSeason(textOrNull(node, "season")),
                    intOrNull(node, "seasonYear"),
                    relCoverUrl,
                    mapScore(intOrNull(node, "averageScore")),
                    buildTitles(relRomaji, relEnglish, relNative, null),
                    relationType
            ));
        }
        return relations;
    }

    private RelationType mapRelationType(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw) {
            case "SEQUEL" -> RelationType.SEQUEL;
            case "PREQUEL" -> RelationType.PREQUEL;
            case "SPIN_OFF" -> RelationType.SPIN_OFF;
            case "SIDE_STORY" -> RelationType.SIDE_STORY;
            default -> null;
        };
    }

    private String textOrNull(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        JsonNode child = node.path(field);
        if (child.isMissingNode() || child.isNull() || !child.isTextual()) {
            return null;
        }
        String value = child.asText().trim();
        return value.isEmpty() ? null : value;
    }

    private Integer intOrNull(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        JsonNode child = node.path(field);
        return child.isInt() ? child.asInt() : null;
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }
}
