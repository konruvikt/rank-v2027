package ru.fsork.dto;

import java.math.BigDecimal;

/**
 * Уровень (статус) соревнования с коэффициентом статуса из раздела 4.2 README.
 */
public enum CompetitionLevel {
  PETROZAVODSK_CHAMPIONSHIP("Чемпионат и первенство г. Петрозаводска", new BigDecimal("0.03")),
  KARELIA_CHAMPIONSHIP("Чемпионат и первенство Республики Карелия", new BigDecimal("0.03")),
  ONEGO_SPRING("Онежская весна", new BigDecimal("0.03")),
  ALL_RUSSIAN("Всероссийские соревнования", new BigDecimal("0.06")),
  KARELIA_CLUB_CUP("Клубный кубок Карелии", new BigDecimal("0.06")),
  RUSSIA_CUP("Кубок России", new BigDecimal("0.09")),
  RUSSIA_FIRST_LEAGUE("Первенство России", new BigDecimal("0.09")),
  RUSSIA_CHAMPIONSHIP("Чемпионат России", new BigDecimal("0.15")),
  NATIONAL_TEAM_OFFICIAL("Официальные соревнования в составе сборной России", new BigDecimal("0.20"));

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
