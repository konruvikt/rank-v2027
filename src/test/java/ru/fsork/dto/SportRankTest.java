package ru.fsork.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SportRankTest {

  // Баллы разрядов из README 4.1: ЗМС = 100 (задано), 3Ю = 5 (задано), остальные — оценки между ними по убыванию.
  @Test
  void pointsFollowSportRankHierarchy() {
    assertEquals(100, SportRank.ZMS.points());
    assertEquals(90, SportRank.MSMK.points());
    assertEquals(80, SportRank.MS.points());
    assertEquals(65, SportRank.KMS.points());
    assertEquals(50, SportRank.FIRST.points());
    assertEquals(35, SportRank.SECOND.points());
    assertEquals(25, SportRank.THIRD.points());
    assertEquals(15, SportRank.FIRST_YOUTH.points());
    assertEquals(10, SportRank.SECOND_YOUTH.points());
    assertEquals(5, SportRank.THIRD_YOUTH.points());
  }

  // Разряд ищется без учёта регистра и пробелов по краям: «кмс» и «  1Ю » находят КМС и 1Ю.
  @Test
  void labelIsFoundIgnoringCaseAndSurroundingSpaces() {
    assertEquals(SportRank.KMS, SportRank.findByLabel("кмс").orElseThrow());
    assertEquals(SportRank.FIRST_YOUTH, SportRank.findByLabel("  1Ю ").orElseThrow());
    assertEquals(SportRank.ZMS, SportRank.findByLabel("ЗМС").orElseThrow());
  }

  // В протоколах обычные разряды пишут и как «1», и как «1р» (р — разряд): «1р», «2р», «3р» → 1, 2, 3.
  @Test
  void labelWithRSuffixIsFoundAsRegularRank() {
    assertEquals(SportRank.FIRST, SportRank.findByLabel("1р").orElseThrow());
    assertEquals(SportRank.SECOND, SportRank.findByLabel("2р").orElseThrow());
    assertEquals(SportRank.THIRD, SportRank.findByLabel("3Р").orElseThrow());
  }

  // Текст, которого нет в таблице разрядов (например «4р»), даёт пустой результат, а не разряд.
  @Test
  void unknownLabelIsNotFound() {
    assertFalse(SportRank.findByLabel("4р").isPresent());
  }

  // Для листа ранга неизвестный разряд приводит к понятной ошибке на русском языке.
  @Test
  void ofLabelRejectsUnknownLabelWithRussianMessage() {
    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> SportRank.ofLabel("4р"));

    assertTrue(exception.getMessage().contains("Неизвестный разряд «4р»"));
  }
}
