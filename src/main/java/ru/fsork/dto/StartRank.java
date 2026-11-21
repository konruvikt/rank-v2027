package ru.fsork.dto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Ранг соревнования участника (Ri) на конкретном зачётном старте.
 */
public record StartRank(
    String participantId,
    Competition competition,
    AgeGroup group,
    int place,
    BigDecimal ri) {

  public StartRank {
    Objects.requireNonNull(participantId, "Идентификатор участника не указан");
    Objects.requireNonNull(competition, "Соревнование не указано");
    Objects.requireNonNull(group, "Возрастная группа не указана");
    Objects.requireNonNull(ri, "Значение Ri не указано");
    if (place < 1) {
      throw new IllegalArgumentException("Место участника не может быть меньше 1");
    }
    if (ri.signum() < 0) {
      throw new IllegalArgumentException("Значение Ri не может быть отрицательным");
    }
  }
}
