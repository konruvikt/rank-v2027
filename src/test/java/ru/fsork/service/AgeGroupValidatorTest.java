package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGroup;

// Проверка для соревнований 2026 года.
// Группы до МЖ20 включительно: цифра — максимальный возраст, нельзя быть старше. Допустим год рождения
// 2026 − возраст и младше, то есть год рождения не раньше 2026 − возраст.
// Группа МЖ21: без ограничения по возрасту, выступать может любой участник.
// Группы от МЖ35: цифра — минимальный возраст, нельзя быть моложе. Допустим год рождения 2026 − возраст и старше.
class AgeGroupValidatorTest {

  private static final int COMPETITION_YEAR = 2026;

  private final AgeGroupValidator validator = new AgeGroupValidator();

  // М10: 2026 − 10 = 2016. Допустимы 2016 (ровно 10 лет) и 2017 (младше), недопустим 2015 (уже 11 лет).
  @Test
  void youngGroupAcceptsBirthYearOfExactAgeAndYounger() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGroup.M10, 2016, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGroup.M10, 2017, COMPETITION_YEAR));
    assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Иванов Иван", AgeGroup.M10, 2015, COMPETITION_YEAR));
  }

  // М20: 2026 − 20 = 2006. Допустим 2006 и младше; 2005 — уже 21 год, в М20 не попадает.
  @Test
  void group20BoundaryIsInclusive() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGroup.M20, 2006, COMPETITION_YEAR));
    assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Иванов Иван", AgeGroup.M20, 2005, COMPETITION_YEAR));
  }

  // М21: группа без ограничения. Участник 2007 г.р. (19 лет) и 1990 г.р. (36 лет) допустимы — возраст не проверяется.
  @Test
  void eliteGroupAcceptsAnyBirthYear() {
    assertDoesNotThrow(() -> validator.validate("Зубов Сергей", AgeGroup.M21, 2007, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Зубов Сергей", AgeGroup.M21, 2005, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Зубов Сергей", AgeGroup.M21, 2004, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Зубов Сергей", AgeGroup.M21, 1990, COMPETITION_YEAR));
  }

  // Ж21: то же, что у М21 — ограничения по возрасту нет.
  @Test
  void eliteWomenGroupAcceptsAnyBirthYear() {
    assertDoesNotThrow(() -> validator.validate("Смирнова Мария", AgeGroup.W21, 2007, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Смирнова Мария", AgeGroup.W21, 1985, COMPETITION_YEAR));
  }

  // Ж20: 2026 − 20 = 2006. Допустим 2006 и младше, 2005 — нет (то же правило «не старше», что у М20).
  @Test
  void womenGroup20BoundaryIsInclusive() {
    assertDoesNotThrow(() -> validator.validate("Смирнова Мария", AgeGroup.W20, 2006, COMPETITION_YEAR));
    assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Смирнова Мария", AgeGroup.W20, 2005, COMPETITION_YEAR));
  }

  // М35: 2026 − 35 = 1991. Группа «нельзя моложе»: допустим 1991 и старше; 1992 — 34 года, недопустим.
  @Test
  void veteranGroupBoundaryIsInclusive() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGroup.M35, 1991, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGroup.M35, 1980, COMPETITION_YEAR));
    assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Иванов Иван", AgeGroup.M35, 1992, COMPETITION_YEAR));
  }

  // Ж18: 2026 − 18 = 2008. Год 2007 (уже 19 лет) недопустим; ошибка на русском с именем, группой и границей года.
  @Test
  void errorMessageNamesParticipantGroupAndAllowedBirthYear() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Петрова Анна", AgeGroup.W18, 2007, COMPETITION_YEAR));

    assertTrue(error.getMessage().contains("Петрова Анна"));
    assertTrue(error.getMessage().contains("Ж18"));
    assertTrue(error.getMessage().contains("2007"));
    assertTrue(error.getMessage().contains("2008"));
  }

  // М20 с годом 2005: сообщение должно говорить «2006 год рождения и младше» — группа «не старше».
  @Test
  void youngGroupErrorMessageSaysBirthYearAndYounger() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Сидоров Олег", AgeGroup.M20, 2005, COMPETITION_YEAR));

    assertTrue(error.getMessage().contains("2006 год рождения и младше"), error.getMessage());
  }

  // М35 с годом 1992: сообщение должно говорить «и старше», так как для групп от 35 лет нельзя быть моложе.
  @Test
  void veteranErrorMessageSaysBirthYearAndOlder() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Сидоров Олег", AgeGroup.M35, 1992, COMPETITION_YEAR));

    assertTrue(error.getMessage().contains("1991 год рождения и старше"), error.getMessage());
  }

  // Год рождения не распознан при разборе протокола: проверить соответствие нельзя, поэтому проверка пропускается.
  @Test
  void unknownBirthYearIsNotValidated() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGroup.M18, null, COMPETITION_YEAR));
  }
}
