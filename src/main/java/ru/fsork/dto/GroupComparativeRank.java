package ru.fsork.dto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Сравнительный ранг соревнования для возрастной группы.
 * Флаг fromAgeGroupTable показывает, что значение взято из таблицы «Ранг возрастной группы».
 */
public record GroupComparativeRank(
    AgeGroup group,
    BigDecimal comparativeRank,
    boolean fromAgeGroupTable) {

  public GroupComparativeRank {
    Objects.requireNonNull(group, "Возрастная группа не указана");
    Objects.requireNonNull(comparativeRank, "Сравнительный ранг не указан");
    if (comparativeRank.signum() < 0) {
      throw new IllegalArgumentException(
          "Сравнительный ранг группы " + group + " не может быть отрицательным");
    }
  }
}
