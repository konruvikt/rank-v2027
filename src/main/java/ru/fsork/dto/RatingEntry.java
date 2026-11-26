package ru.fsork.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Строка листа ранга: текущий ранг (ТР) участника и ранг соревнования (Ri) в протоколе, из которого получен лист.
 * Ri сохраняется в кэше файла ранга и используется при расчёте окна следующих стартов.
 * Ранги предыдущих стартов окна (без текущего старта) с коэффициентами затухания только выводятся в файл.
 * Год рождения может быть null, если его не удалось распознать в протоколе.
 * Разряд может быть null, если его нет ни в протоколе, ни в листе ранга.
 * Ri может быть null для записей, прочитанных из файла ранга без колонки Ri.
 * ТР до нормировки (лидер = 100) хранится в rawCurrentRank и выводится в файл; null, если не рассчитан.
 * Детали расчёта Ri (calculationDetails) выводятся в файл для проверки; null для участников без Ri и для записей из файла.
 */
public record RatingEntry(
    String participantId,
    String firstName,
    String lastName,
    Integer birthYear,
    String team,
    SportRank sportRank,
    AgeGenderGroup group,
    BigDecimal currentRank,
    BigDecimal competitionRank,
    List<WindowRank> previousWindowRanks,
    BigDecimal rawCurrentRank,
    RankCalculationDetails calculationDetails) {

  public RatingEntry {
    Objects.requireNonNull(participantId, "Идентификатор участника не указан");
    Objects.requireNonNull(firstName, "Имя участника не указано");
    Objects.requireNonNull(lastName, "Фамилия участника не указана");
    Objects.requireNonNull(team, "Команда участника не указана");
    Objects.requireNonNull(group, "Возрастная группа не указана");
    Objects.requireNonNull(currentRank, "Текущий ранг участника не указан");
    Objects.requireNonNull(previousWindowRanks, "Ранги предыдущих стартов участника не указаны");
    previousWindowRanks = List.copyOf(previousWindowRanks);
    if (currentRank.signum() < 0) {
      throw new IllegalArgumentException(
          "Текущий ранг участника " + lastName + " " + firstName + " не может быть отрицательным");
    }
    if (competitionRank != null && competitionRank.signum() < 0) {
      throw new IllegalArgumentException(
          "Ранг соревнования участника " + lastName + " " + firstName + " не может быть отрицательным");
    }
  }

  public RatingEntry(
      String participantId,
      String firstName,
      String lastName,
      Integer birthYear,
      String team,
      AgeGenderGroup group,
      BigDecimal currentRank,
      BigDecimal competitionRank,
      List<WindowRank> previousWindowRanks,
      BigDecimal rawCurrentRank,
      RankCalculationDetails calculationDetails) {
    this(participantId, firstName, lastName, birthYear, team, null, group, currentRank, competitionRank,
        previousWindowRanks, rawCurrentRank, calculationDetails);
  }

  public RatingEntry(
      String participantId,
      String firstName,
      String lastName,
      Integer birthYear,
      String team,
      AgeGenderGroup group,
      BigDecimal currentRank,
      BigDecimal competitionRank,
      List<WindowRank> previousWindowRanks) {
    this(participantId, firstName, lastName, birthYear, team, group, currentRank, competitionRank,
        previousWindowRanks, null, null);
  }

  public RatingEntry(
      String participantId,
      String firstName,
      String lastName,
      Integer birthYear,
      String team,
      AgeGenderGroup group,
      BigDecimal currentRank,
      BigDecimal competitionRank) {
    this(participantId, firstName, lastName, birthYear, team, group, currentRank, competitionRank, List.of());
  }

  public RatingEntry(
      String participantId,
      String firstName,
      String lastName,
      Integer birthYear,
      String team,
      AgeGenderGroup group,
      BigDecimal currentRank) {
    this(participantId, firstName, lastName, birthYear, team, group, currentRank, null, List.of());
  }

  public RatingEntry withCurrentRank(BigDecimal rank) {
    return new RatingEntry(participantId, firstName, lastName, birthYear, team, sportRank, group, rank,
        competitionRank, previousWindowRanks, rawCurrentRank, calculationDetails);
  }

  public RatingEntry withRawCurrentRank(BigDecimal rank) {
    return new RatingEntry(participantId, firstName, lastName, birthYear, team, sportRank, group, currentRank,
        competitionRank, previousWindowRanks, rank, calculationDetails);
  }

  public RatingEntry withCompetitionRank(BigDecimal rank) {
    return new RatingEntry(participantId, firstName, lastName, birthYear, team, sportRank, group, currentRank,
        rank, previousWindowRanks, rawCurrentRank, calculationDetails);
  }

  public RatingEntry withPreviousWindowRanks(List<WindowRank> ranks) {
    return new RatingEntry(participantId, firstName, lastName, birthYear, team, sportRank, group, currentRank,
        competitionRank, ranks, rawCurrentRank, calculationDetails);
  }

  public RatingEntry withCalculationDetails(RankCalculationDetails details) {
    return new RatingEntry(participantId, firstName, lastName, birthYear, team, sportRank, group, currentRank,
        competitionRank, previousWindowRanks, rawCurrentRank, details);
  }

  /**
   * Возвращает запись с данными из протокола: возрастную группу, команду и разряд.
   * Команда заменяется, только если протокол её содержит (не пустая). Разряд заменяется, только если протокол его содержит.
   * Группа всегда берётся из протокола: в каждом старте участник может выступать в своей группе.
   * Год рождения не меняется: он остаётся из листа ранга.
   */
  public RatingEntry withProtocolData(RatingEntry protocolEntry) {
    return new RatingEntry(
        participantId,
        firstName,
        lastName,
        birthYear,
        protocolEntry.team().isBlank() ? team : protocolEntry.team(),
        protocolEntry.sportRank() != null ? protocolEntry.sportRank() : sportRank,
        protocolEntry.group(),
        currentRank,
        competitionRank,
        previousWindowRanks,
        rawCurrentRank,
        calculationDetails);
  }
}
