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

  // Таблица количества лучших для t_сравнит из rating.comparative-time.top-count-by-participants: от 2 участников — 2 (оба),
  // от 3 — 3, от 5 — 4, от 7 — 5 (диапазоны: 2; 3–4; 5–6; 7 и больше).
  @Test
  void comparativeTimeTopCountTableIsReadFromConfig() {
    assertEquals(Map.of(2, 2, 3, 3, 5, 4, 7, 5), RatingConfig.comparativeTimeTopCountByParticipants());
  }

  // Таблица количества лучших для Rсор из rating.competition-rank.top-count-by-participants: от 2 участников — 2 лучших,
  // от 4 — 3, от 6 — 4, от 8 — 5.
  @Test
  void competitionRankTopCountTableIsReadFromConfig() {
    assertEquals(Map.of(2, 2, 4, 3, 6, 4, 8, 5), RatingConfig.competitionRankTopCountByParticipants());
  }
}
