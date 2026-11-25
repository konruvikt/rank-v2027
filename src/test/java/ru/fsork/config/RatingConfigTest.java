package ru.fsork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.Map;
import java.util.NavigableMap;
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

  // Таблица «Ранг возрастной группы» из раздела 4.1 README: 21 → 85, 21А → 70, 55 → 50, 80 → 10.
  @Test
  void ageGroupRankIsReadFromConfig() {
    Map<String, BigDecimal> table = RatingConfig.ageGroupRank();

    assertEquals(0, new BigDecimal("85").compareTo(table.get("21")));
    assertEquals(0, new BigDecimal("70").compareTo(table.get("21A")));
    assertEquals(0, new BigDecimal("50").compareTo(table.get("55")));
    assertEquals(0, new BigDecimal("10").compareTo(table.get("80")));
  }

  // Доли из rating.comparative-time и rating.competition-rank: 0.67 (≈ 2/3) и 0.34 (≈ 1/3) участников группы.
  @Test
  void comparativeTimeAndCompetitionRankShareAreReadFromConfig() {
    assertEquals(0, new BigDecimal("0.67").compareTo(RatingConfig.comparativeTimeBestShare()));
    assertEquals(0, new BigDecimal("0.34").compareTo(RatingConfig.competitionRankTopShare()));
  }

  // Максимальное число лучших участников для Rсор из rating.competition-rank.max-top-count: 5 (даже если доля дала бы больше).
  @Test
  void competitionRankMaxTopCountIsReadFromConfig() {
    assertEquals(5, RatingConfig.competitionRankMaxTopCount());
  }
}
