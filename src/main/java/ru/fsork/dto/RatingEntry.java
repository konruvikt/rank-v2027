package ru.fsork.dto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Строка листа текущего рейтинга: текущий ранг (ТР) участника.
 * Год рождения может быть null, если его не удалось распознать в протоколе.
 */
public record RatingEntry(
    String participantId,
    String firstName,
    String lastName,
    Integer birthYear,
    String team,
    AgeGroup group,
    BigDecimal currentRank) {

  public RatingEntry {
    Objects.requireNonNull(participantId, "Идентификатор участника не указан");
    Objects.requireNonNull(firstName, "Имя участника не указано");
    Objects.requireNonNull(lastName, "Фамилия участника не указана");
    Objects.requireNonNull(team, "Команда участника не указана");
    Objects.requireNonNull(group, "Возрастная группа не указана");
    Objects.requireNonNull(currentRank, "Текущий ранг участника не указан");
    if (currentRank.signum() < 0) {
      throw new IllegalArgumentException(
          "Текущий ранг участника " + lastName + " " + firstName + " не может быть отрицательным");
    }
  }

  public RatingEntry withCurrentRank(BigDecimal rank) {
    return new RatingEntry(participantId, firstName, lastName, birthYear, team, group, rank);
  }

  /**
   * Возвращает запись с данными из протокола: возрастную группу и команду.
   * Команда заменяется, только если протокол её содержит (не пустая).
   * Группа всегда берётся из протокола: в каждом старте участник может выступать в своей группе.
   * Год рождения не меняется: он остаётся из листа рейтинга.
   */
  public RatingEntry withProtocolData(RatingEntry protocolEntry) {
    return new RatingEntry(
        participantId,
        firstName,
        lastName,
        birthYear,
        protocolEntry.team().isBlank() ? team : protocolEntry.team(),
        protocolEntry.group(),
        currentRank);
  }
}
