package ru.fsork.dto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Ri участника в одном старте окна вместе с коэффициентом затухания этого старта.
 * Пропущенный старт имеет Ri = 0.
 */
public record WindowRank(BigDecimal competitionRank, BigDecimal coefficient) {

  public WindowRank {
    Objects.requireNonNull(competitionRank, "Ранг соревнования участника в старте не указан");
    Objects.requireNonNull(coefficient, "Коэффициент затухания старта не указан");
  }

  /**
   * Взвешенное значение старта: Ri × коэффициент без округления.
   */
  public BigDecimal weighted() {
    return competitionRank.multiply(coefficient);
  }
}
