package ru.fsork.dto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Строка листа текущего рейтинга: текущий ранг (ТР) участника.
 */
public record RatingEntry(
    String participantId,
    String firstName,
    String lastName,
    AgeGroup group,
    BigDecimal currentRank) {

  public RatingEntry {
    Objects.requireNonNull(participantId, "Идентификатор участника не указан");
    Objects.requireNonNull(firstName, "Имя участника не указано");
    Objects.requireNonNull(lastName, "Фамилия участника не указана");
    Objects.requireNonNull(group, "Возрастная группа не указана");
    Objects.requireNonNull(currentRank, "Текущий ранг участника не указан");
    if (currentRank.signum() < 0) {
      throw new IllegalArgumentException(
          "Текущий ранг участника " + lastName + " " + firstName + " не может быть отрицательным");
    }
  }

  public RatingEntry withCurrentRank(BigDecimal rank) {
    return new RatingEntry(participantId, firstName, lastName, group, rank);
  }
}
