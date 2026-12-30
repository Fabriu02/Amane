package com.amane.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class SearchTextNormalizerTest {

    @Test
    void normalizesPunctuationDiacriticsAndWhitespace() {
        assertThat(SearchTextNormalizer.normalize("Steins;Gate")).isEqualTo("steins gate");
        assertThat(SearchTextNormalizer.normalize("Re:Zero")).isEqualTo("re zero");
        assertThat(SearchTextNormalizer.normalize("Fantasía")).isEqualTo("fantasia");
        assertThat(SearchTextNormalizer.normalize("  Sousou   no::Frieren  ")).isEqualTo("sousou no frieren");
        assertThat(SearchTextNormalizer.normalize(null)).isEmpty();
        assertThat(SearchTextNormalizer.normalize("   ")).isEmpty();
    }

    @Test
    void extractsAtMostFiveNonEmptyTokens() {
        assertThat(SearchTextNormalizer.tokens("Steins;Gate")).containsExactly("steins", "gate");
        assertThat(SearchTextNormalizer.tokens("Frieren: Beyond Journey's End")).containsExactly(
                "frieren", "beyond", "journey", "s", "end"
        );
        assertThat(SearchTextNormalizer.tokens("one two three four five six seven"))
                .containsExactly("one", "two", "three", "four", "five");
        assertThat(SearchTextNormalizer.tokens(";;;")).isEmpty();
        assertThat(SearchTextNormalizer.tokens(null)).isEqualTo(List.of());
    }
}
