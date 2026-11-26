package ru.fsork.service;

import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.Gender;

/**
 * Проверка соответствия возрастной группы и года рождения участника (README, раздел 3.3).
 * Группы до 20 лет включительно (МЖ10–МЖ20): год рождения не раньше {@code год соревнований − возраст},
 * то есть участник не может быть старше группы.
 * Группа МЖ21: без ограничения по возрасту.
 * Группы от 35 лет (МЖ35 и старше): год рождения не позже {@code год соревнований − возраст},
 * то есть участник не может быть моложе группы.
 * Граница группы смещается на {@link #AGE_TOLERANCE_YEARS} год в сторону допуска: отклонение на один год не ошибка.
 */
class AgeGroupValidator {

  private static final int MAX_YOUNG_GROUP_AGE = 20;
  private static final int UNRESTRICTED_GROUP_AGE = 21;
  static final int AGE_TOLERANCE_YEARS = 1;

  /**
   * Проверяет, может ли участник с указанным годом рождения выступать в группе.
   * Если год рождения неизвестен или группа без ограничения (МЖ21), проверка пропускается.
   *
   * @throws IllegalArgumentException если год рождения отличается от границы группы больше чем на {@link #AGE_TOLERANCE_YEARS} год
   */
  void validate(String participantName, AgeGenderGroup group, Integer birthYear, int competitionYear) {
    if (birthYear == null || group.age() == UNRESTRICTED_GROUP_AGE) {
      return;
    }
    int limitYear = competitionYear - group.age();
    boolean youngGroup = group.age() <= MAX_YOUNG_GROUP_AGE;
    int boundYear = youngGroup ? limitYear - AGE_TOLERANCE_YEARS : limitYear + AGE_TOLERANCE_YEARS;
    boolean fits = youngGroup ? birthYear >= boundYear : birthYear <= boundYear;
    if (!fits) {
      String rule = youngGroup ? boundYear + " год рождения и младше" : boundYear + " год рождения и старше";
      throw new IllegalArgumentException("Участник " + participantName + " с годом рождения " + birthYear
          + " не может выступать в группе " + groupLabel(group) + " в " + competitionYear
          + " году: допустим " + rule);
    }
  }

  private static String groupLabel(AgeGenderGroup group) {
    String gender = group.gender() == Gender.MALE ? "М" : "Ж";
    return gender + group.age();
  }
}
