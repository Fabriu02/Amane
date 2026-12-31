package com.amane.domain.policy;

import com.amane.domain.model.AmaneScoreMetric;
import com.amane.domain.model.Anime;
import com.amane.domain.model.EpisodeCommunityScore;
import com.amane.domain.model.EpisodeScoreAggregate;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure domain Bayesian shrinkage calculator for community episode ratings (ADR-012 §2.3, RN-045).
 * Formula: communityScore = (v * R_episode + C * M_prior) / (v + C), with C = 5.
 */
public class BayesianEpisodeScoreCalculator {

    public static final int REGULARIZATION_C = 5;
    public static final int PRIOR_MIN_VOTES = 10;
    public static final int REPRESENTATIVE_THRESHOLD = 5;
    public static final String LABEL_IN_CALIBRATION = "IN_CALIBRATION";
    public static final String LABEL_REPRESENTATIVE = "REPRESENTATIVE_SAMPLE";

    private static final BigDecimal DEFAULT_PRIOR = new BigDecimal("7.00");
    private static final BigDecimal MIN_SCORE = new BigDecimal("1.00");
    private static final BigDecimal MAX_SCORE = new BigDecimal("10.00");

    /**
     * Resolves the prior M_prior: representative amane_score -> global_score -> 7.00.
     */
    public BigDecimal resolvePrior(Anime anime) {
        if (anime != null) {
            AmaneScoreMetric metric = anime.amaneMetric();
            if (metric != null
                    && metric.amaneScore() != null
                    && metric.voteCount() >= PRIOR_MIN_VOTES) {
                return metric.amaneScore();
            }
            if (anime.globalScore() != null) {
                return anime.globalScore();
            }
        }
        return DEFAULT_PRIOR;
    }

    /**
     * Calculates the instantaneous Bayesian community score and confidence label.
     */
    public EpisodeCommunityScore calculate(long voteCount, BigDecimal averageScore, Anime anime) {
        if (voteCount <= 0 || averageScore == null) {
            return new EpisodeCommunityScore(null, Math.max(voteCount, 0), null);
        }
        BigDecimal v = BigDecimal.valueOf(voteCount);
        BigDecimal c = BigDecimal.valueOf(REGULARIZATION_C);
        BigDecimal prior = resolvePrior(anime);

        BigDecimal numerator = v.multiply(averageScore).add(c.multiply(prior));
        BigDecimal denominator = v.add(c);
        BigDecimal score = numerator.divide(denominator, 2, RoundingMode.HALF_UP);
        if (score.compareTo(MIN_SCORE) < 0) {
            score = MIN_SCORE;
        } else if (score.compareTo(MAX_SCORE) > 0) {
            score = MAX_SCORE;
        }

        String label = voteCount < REPRESENTATIVE_THRESHOLD
                ? LABEL_IN_CALIBRATION
                : LABEL_REPRESENTATIVE;
        return new EpisodeCommunityScore(score, voteCount, label);
    }

    public EpisodeCommunityScore calculate(EpisodeScoreAggregate aggregate, Anime anime) {
        if (aggregate == null) {
            return EpisodeCommunityScore.empty();
        }
        return calculate(aggregate.voteCount(), aggregate.averageScore(), anime);
    }
}
