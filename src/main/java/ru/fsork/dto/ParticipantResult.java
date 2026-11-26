package ru.fsork.dto;

import java.time.Duration;
import java.util.Objects;

/**
 * Результат участника на соревновании.
 * Время хранится с точностью до секунды. Для участника со статусом FINISHED обязательны место и время.
 * Идентификатор участника может быть null: он присваивается после сопоставления с рангом.
 * Год рождения может быть null, если в протоколе он не распознан; команда — пустая строка, если её нет в протоколе.
 * Разряд — null, если в протоколе его нет или он не входит в таблицу разрядов {@link SportRank}.
 */
public record ParticipantResult(
    String participantId,
    String firstName,
    String lastName,
    Integer birthYear,
    String team,
    SportRank sportRank,
    ParticipantStatus status,
    Integer place,
    Duration time) {

  public ParticipantResult(
      String participantId,
      String firstName,
      String lastName,
      Integer birthYear,
      String team,
      ParticipantStatus status,
      Integer place,
      Duration time) {
    this(participantId, firstName, lastName, birthYear, team, null, status, place, time);
  }

  public ParticipantResult {
    Objects.requireNonNull(firstName, "Имя участника не указано");
    Objects.requireNonNull(lastName, "Фамилия участника не указана");
    Objects.requireNonNull(team, "Команда участника не указана");
    Objects.requireNonNull(status, "Статус участника не указан");
    String fullName = lastName + " " + firstName;
    if (status == ParticipantStatus.FINISHED) {
      if (place == null || place < 1) {
        throw new IllegalArgumentException(
            "Участник " + fullName + " финишировал, но место не указано или меньше 1");
      }
      if (time == null || time.isNegative() || time.isZero()) {
        throw new IllegalArgumentException(
            "Участник " + fullName + " финишировал, но время не указано или не положительно");
      }
    }
    if (time != null && time.getNano() != 0) {
      throw new IllegalArgumentException(
          "Время участника " + fullName + " должно быть указано с точностью до секунды");
    }
  }

  public boolean hasResult() {
    return status == ParticipantStatus.FINISHED;
  }

  public ParticipantResult withParticipantId(String participantId) {
    return new ParticipantResult(participantId, firstName, lastName, birthYear, team, sportRank, status, place, time);
  }
}
