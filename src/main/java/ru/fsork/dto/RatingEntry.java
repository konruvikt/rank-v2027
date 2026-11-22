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
   * Возвращает запись с данными участника из протокола: год рождения и команду.
   * Значение из протокола заменяет текущее, только если протокол его содержит (год не null, команда не пустая).
   */
  public RatingEntry withProtocolData(Integer protocolBirthYear, String protocolTeam) {
    return new RatingEntry(
        participantId,
        firstName,
        lastName,
        protocolBirthYear != null ? protocolBirthYear : birthYear,
        protocolTeam.isBlank() ? team : protocolTeam,
        group,
        currentRank);
  }
}
