package ru.fsork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.Map;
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

  // Доля лучших для t_сравнит из rating.comparative-time: 0.5 (1/2) участников группы.
  @Test
  void comparativeTimeBestShareIsReadFromConfig() {
    assertEquals(0, new BigDecimal("0.5").compareTo(RatingConfig.comparativeTimeBestShare()));
  }

  // Таблица количества лучших для Rсор из rating.competition-rank.top-count-by-participants: от 2 участников — 2 лучших,
  // от 4 — 3, от 6 — 4, от 8 — 5.
  @Test
  void competitionRankTopCountTableIsReadFromConfig() {
    assertEquals(Map.of(2, 2, 4, 3, 6, 4, 8, 5), RatingConfig.competitionRankTopCountByParticipants());
  }

  // Максимальное число лучших участников для t_сравнит из rating.comparative-time.max-top-count: 8 (даже если доля дала бы больше).
  @Test
  void comparativeTimeMaxTopCountIsReadFromConfig() {
    assertEquals(8, RatingConfig.comparativeTimeMaxTopCount());
  }
}
