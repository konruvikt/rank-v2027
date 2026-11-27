package ru.fsork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class RatingConfigTest {

  // Окно и процент лучших читаются из секций rating.window и rating.top в application.yml.
  // Окно 10 стартов, самый старый старт окна весит 0,91 (убывание 1,00 → 0,91), зачётными считаются 50% стартов окна.
  @Test
  void windowAndTopPercentAreReadFromConfig() {
    assertEquals(10, RatingConfig.windowSize());
    assertEquals(0, new BigDecimal("0.91").compareTo(RatingConfig.windowMinCoefficient()));
    assertEquals(0, new BigDecimal("0.5").compareTo(RatingConfig.topPercent()));
  }

  // Доли из rating.comparative-time и rating.competition-rank: 0.5 (1/2) и 0.34 (≈ 1/3) участников группы. и rating.competition-rank: 0.5 (1/2) и 0.34 (≈ 1/3) участников группы.
  @Test
  void comparativeTimeAndCompetitionRankShareAreReadFromConfig() {
    assertEquals(0, new BigDecimal("0.5").compareTo(RatingConfig.comparativeTimeBestShare()));
    assertEquals(0, new BigDecimal("0.34").compareTo(RatingConfig.competitionRankTopShare()));
  }

  // Максимальное число лучших участников для Rсор из rating.competition-rank.max-top-count: 5 (даже если доля дала бы больше).
  @Test
  void competitionRankMaxTopCountIsReadFromConfig() {
    assertEquals(5, RatingConfig.competitionRankMaxTopCount());
  }

  // Максимальное число лучших участников для t_сравнит из rating.comparative-time.max-top-count: 8 (даже если доля дала бы больше).
  @Test
  void comparativeTimeMaxTopCountIsReadFromConfig() {
    assertEquals(8, RatingConfig.comparativeTimeMaxTopCount());
  }
}
