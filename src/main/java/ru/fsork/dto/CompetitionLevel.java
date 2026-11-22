package ru.fsork.dto;

import java.math.BigDecimal;

/**
 * Уровень (статус) соревнования с коэффициентом статуса из раздела 4.2 README.
 */
public enum CompetitionLevel {
  PRIMARY_SPORT_SCHOOL("Первенство спортивной школы", new BigDecimal("0.01")),
  PETROZAVODSK_CHAMPIONSHIP("Чемпионат и первенство г. Петрозаводска", new BigDecimal("0.03")),
  KARELIA_CHAMPIONSHIP("Чемпионат и первенство Республики Карелия", new BigDecimal("0.03")),
  ONEGO_SPRING("Онежская весна", new BigDecimal("0.03")),
  KARELIA_CLUB_CUP("Клубный кубок Карелии", new BigDecimal("0.06")),
  NORTHWEST_FEDERAL_DISTRICT("Чемпионат и Первенство СЗФО", new BigDecimal("0.06"));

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
