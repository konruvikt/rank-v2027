package ru.fsork.service;

import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.Gender;

/**
 * Проверка соответствия возрастной группы и года рождения участника (README, раздел 3.3).
 * Группы до 20 лет включительно: год рождения не раньше {@code год соревнований − возраст}.
 * Группы 21 год и старше: год рождения не позже {@code год соревнований − возраст}.
 */
class AgeGroupValidator {

  private static final int MAX_YOUNG_GROUP_AGE = 20;

  /**
   * Проверяет, может ли участник с указанным годом рождения выступать в группе.
   * Если год рождения неизвестен, проверка невозможна и пропускается.
   *
   * @throws IllegalArgumentException если год рождения не соответствует группе
   */
  void validate(String participantName, AgeGroup group, Integer birthYear, int competitionYear) {
    if (birthYear == null) {
      return;
    }
    int limitYear = competitionYear - group.age();
    boolean youngGroup = group.age() <= MAX_YOUNG_GROUP_AGE;
    boolean fits = youngGroup ? birthYear >= limitYear : birthYear <= limitYear;
    if (!fits) {
      String rule = youngGroup ? limitYear + " год рождения и младше" : limitYear + " год рождения и старше";
      throw new IllegalArgumentException("Участник " + participantName + " с годом рождения " + birthYear
          + " не может выступать в группе " + groupLabel(group) + " в " + competitionYear
          + " году: допустим " + rule);
    }
  }

  private static String groupLabel(AgeGroup group) {
    String gender = group.gender() == Gender.MALE ? "М" : "Ж";
    return gender + group.age();
  }
}
