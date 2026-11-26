package ru.fsork.dto;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Спортивный разряд или звание участника из колонки «Разр.» протокола. Баллы используются для расчёта Rсор (README 4.1).
 */
public enum SportRank {
  ZMS("ЗМС", 100),
  MSMK("МСМК", 90),
  MS("МС", 80),
  KMS("КМС", 65),
  FIRST("1", 50),
  SECOND("2", 35),
  THIRD("3", 25),
  FIRST_YOUTH("1Ю", 15),
  SECOND_YOUTH("2Ю", 10),
  THIRD_YOUTH("3Ю", 5);

  private final String label;
  private final int points;

  SportRank(String label, int points) {
    this.label = label;
    this.points = points;
  }

  public String label() {
    return label;
  }

  public int points() {
    return points;
  }

  /**
   * Находит разряд по тексту без учёта регистра, например «кмс» → КМС.
   *
   * @return разряд или пустой Optional, если текст не входит в таблицу разрядов
   */
  public static Optional<SportRank> findByLabel(String text) {
    String normalized = text.trim().toUpperCase(Locale.ROOT).replaceFirst("^([123])Р$", "$1");
    return Arrays.stream(values())
        .filter(sportRank -> sportRank.label.equals(normalized))
        .findFirst();
  }

  /**
   * Находит разряд по тексту из листа ранга, например «кмс» → КМС.
   *
   * @throws IllegalArgumentException если текст не входит в таблицу разрядов
   */
  public static SportRank ofLabel(String text) {
    return findByLabel(text).orElseThrow(() -> new IllegalArgumentException(
        "Неизвестный разряд «" + text + "»: допустимы ЗМС, МСМК, МС, КМС, 1, 2, 3, 1Ю, 2Ю, 3Ю"));
  }
}
