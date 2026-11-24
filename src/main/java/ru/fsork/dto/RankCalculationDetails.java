package ru.fsork.dto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Промежуточные значения расчёта Ri участника на старте, которые выводятся в файл ранга для проверки.
 *
 * @param timeRatio       первый множитель: t_сравнит / t_участника
 * @param comparativeRank Rсор — ранг соревнований группы
 * @param placeMultiplier третий множитель расчёта Ri: 1 − k × ((S − 1) / (N − 1))
 */
public record RankCalculationDetails(
    BigDecimal timeRatio,
    BigDecimal comparativeRank,
    BigDecimal placeMultiplier) {

  public RankCalculationDetails {
    Objects.requireNonNull(timeRatio, "Первый множитель не указан");
    Objects.requireNonNull(comparativeRank, "Rсор не указан");
    Objects.requireNonNull(placeMultiplier, "Третий множитель не указан");
  }
}
