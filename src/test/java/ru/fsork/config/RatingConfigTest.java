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

  // Таблица 3.1 README: 9 и больше → 5 лучших, 7–8 → 4, 5–6 → 3, 3–4 → 2, 1–2 → 1.
  @Test
  void comparativeTimeBestCountIsReadFromConfig() {
    NavigableMap<Integer, Integer> table = RatingConfig.comparativeTimeBestCount();

    assertEquals(1, table.floorEntry(2).getValue());
    assertEquals(2, table.floorEntry(4).getValue());
    assertEquals(3, table.floorEntry(6).getValue());
    assertEquals(4, table.floorEntry(8).getValue());
    assertEquals(5, table.floorEntry(9).getValue());
  }

  // Таблица 4.1 README: 9 и больше → 7 лучших в ТР, 7–8 → 6, 6 → 5, 1–5 → все участники.
  @Test
  void competitionRankTopCountIsReadFromConfig() {
    NavigableMap<Integer, Integer> table = RatingConfig.competitionRankTopCount();

    assertEquals(5, table.floorEntry(3).getValue());
    assertEquals(5, table.floorEntry(6).getValue());
    assertEquals(6, table.floorEntry(7).getValue());
    assertEquals(7, table.floorEntry(9).getValue());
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
}
