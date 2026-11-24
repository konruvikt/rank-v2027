package ru.fsork.dto;

import java.math.BigDecimal;

/**
 * Уровень (статус) соревнования с коэффициентом статуса из раздела 4.2 README.
 */
public enum CompetitionLevel {
  PRIMARY_SPORT_SCHOOL("Первенство спортивной школы", new BigDecimal("0.75")),
  PETROZAVODSK_CHAMPIONSHIP("Чемпионат и первенство г. Петрозаводска", new BigDecimal("0.8")),
  KARELIA_CHAMPIONSHIP("Чемпионат и первенство Республики Карелия", new BigDecimal("0.85")),
  ONEGO_SPRING("Онежская весна", new BigDecimal("0.9")),
  NORTHWEST_FEDERAL_DISTRICT("Чемпионат и Первенство СЗФО", new BigDecimal("0.95")),
  KARELIA_CLUB_CUP("Клубный кубок Карелии", new BigDecimal("1.00"));

  private final String russianName;
  private final BigDecimal statusCoefficient;

  CompetitionLevel(String russianName, BigDecimal statusCoefficient) {
    this.russianName = russianName;
    this.statusCoefficient = statusCoefficient;
  }

  public String russianName() {
    return russianName;
  }

  public BigDecimal statusCoefficient() {
    return statusCoefficient;
  }
}
