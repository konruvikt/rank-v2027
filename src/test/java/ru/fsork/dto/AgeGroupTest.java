package ru.fsork.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AgeGroupTest {

  // Таблица «Ранг возрастной группы» (README 4.1, application.yml не используется): 21 → 85, 21А → 75, 55 → 55, 80 → 10.
  @Test
  void defaultRankTableMatchesRules() {
    assertEquals(0, new BigDecimal("85").compareTo(AgeGroup.AGE_21.defaultRank()));
    assertEquals(0, new BigDecimal("75").compareTo(AgeGroup.AGE_21A.defaultRank()));
    assertEquals(0, new BigDecimal("55").compareTo(AgeGroup.AGE_55.defaultRank()));
    assertEquals(0, new BigDecimal("10").compareTo(AgeGroup.AGE_80.defaultRank()));
  }

  // Ранг по умолчанию и порог среднего балла по энаму AgeGroup (README 4.3): пик порога 70 на группе 21, у М35 — 50.
  // Средний балл М21 в протоколах 2026: ЧиП РК (кейс 2) 51,5, ККК (кейс 1) 74,0. Порог 70 лежит между ними.
  // Порог 35 лет — 50: средний балл ЧиП РК М35 (кейс 2) 24,6 ниже порога. Пороги убывают от 21 года к 10 и 80 годам.
  @Test
  void sportRankAverageThresholdPeaksAtAge21AndDecreasesToEdges() {
    assertEquals(70, AgeGroup.AGE_21.sportRankAverageThreshold());
    assertEquals(50, AgeGroup.AGE_35.sportRankAverageThreshold());
    assertEquals(4, AgeGroup.AGE_10.sportRankAverageThreshold());
    assertEquals(5, AgeGroup.AGE_80.sportRankAverageThreshold());
    for (AgeGroup group : AgeGroup.values()) {
      assertTrue(group.sportRankAverageThreshold() <= AgeGroup.AGE_21.sportRankAverageThreshold(),
          "Порог " + group + " не должен превышать порог AGE_21");
    }
    assertTrue(AgeGroup.AGE_10.sportRankAverageThreshold() < AgeGroup.AGE_14.sportRankAverageThreshold());
    assertTrue(AgeGroup.AGE_14.sportRankAverageThreshold() < AgeGroup.AGE_18.sportRankAverageThreshold());
    assertTrue(AgeGroup.AGE_18.sportRankAverageThreshold() < AgeGroup.AGE_20.sportRankAverageThreshold());
    assertTrue(AgeGroup.AGE_35.sportRankAverageThreshold() > AgeGroup.AGE_55.sportRankAverageThreshold());
    assertTrue(AgeGroup.AGE_55.sportRankAverageThreshold() > AgeGroup.AGE_80.sportRankAverageThreshold());
  }
}
