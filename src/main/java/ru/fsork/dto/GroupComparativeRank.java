package ru.fsork.dto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Ранг соревнований (Rсор) для возрастной группы.
 */
public record GroupComparativeRank(AgeGenderGroup group, BigDecimal comparativeRank) {

  public GroupComparativeRank {
    Objects.requireNonNull(group, "Возрастная группа не указана");
    Objects.requireNonNull(comparativeRank, "Сравнительный ранг не указан");
    if (comparativeRank.signum() < 0) {
      throw new IllegalArgumentException(
          "Сравнительный ранг группы " + group + " не может быть отрицательным");
    }
  }
}
