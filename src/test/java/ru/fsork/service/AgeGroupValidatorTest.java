package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;

// Проверка для соревнований 2026 года.
// Группы до МЖ20 включительно: цифра — максимальный возраст, нельзя быть старше. Допустим год рождения
// 2026 − возраст и младше, то есть год рождения не раньше 2026 − возраст.
// Группа МЖ21: без ограничения по возрасту, выступать может любой участник.
// Группы от МЖ35: цифра — минимальный возраст, нельзя быть моложе. Допустим год рождения 2026 − возраст и старше.
// Допуск ±1 год: отклонение года рождения от границы группы на один год в любую сторону не является ошибкой.
class AgeGroupValidatorTest {

  private static final int COMPETITION_YEAR = 2026;

  private final AgeGroupValidator validator = new AgeGroupValidator();

  // М10: 2026 − 10 = 2016, с допуском 2015. Допустимы 2015 (на год старше границы), 2016 и 2017 (младше).
  // Недопустим 2014: ему уже 12 лет, это на два года больше допустимого.
  @Test
  void youngGroupAcceptsBirthYearWithOneYearToleranceAndYounger() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGenderGroup.M10, 2015, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGenderGroup.M10, 2016, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGenderGroup.M10, 2017, COMPETITION_YEAR));
    assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Иванов Иван", AgeGenderGroup.M10, 2014, COMPETITION_YEAR));
  }

  // М20: 2026 − 20 = 2006, с допуском 2005. Допустим 2005 (21 год, на год больше) и 2006 и младше;
  // 2004 — уже 22 года, на два года больше допустимого, недопустим.
  @Test
  void group20BoundaryIsInclusiveWithOneYearTolerance() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGenderGroup.M20, 2005, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGenderGroup.M20, 2006, COMPETITION_YEAR));
    assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Иванов Иван", AgeGenderGroup.M20, 2004, COMPETITION_YEAR));
  }

  // Случаи из протоколов Онежской весны 2026, которые раньше отбрасывались. Отклонение ровно на год — допустимо:
  // Ж10: 2026 − 10 = 2016, допуск 2015 — год 2015 допустим; Ж18: 2026 − 18 = 2008, допуск 2007 — 2007 допустим;
  // Ж45: 2026 − 45 = 1981, допуск 1982 — 1982 допустим; М12: 2026 − 12 = 2014, допуск 2013 — 2013 допустим.
  @Test
  void reportedBirthYearsWithOneYearDeviationAreAccepted() {
    assertDoesNotThrow(() -> validator.validate("Кобкина Алиса", AgeGenderGroup.W10, 2015, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Ерошкина Мария", AgeGenderGroup.W10, 2015, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Кононова Марта", AgeGenderGroup.W18, 2007, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Сергеева Анна", AgeGenderGroup.W45, 1982, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Соколов Дмитрий", AgeGenderGroup.M12, 2013, COMPETITION_YEAR));
  }

  // М21: группа без ограничения. Участник 2007 г.р. (19 лет) и 1990 г.р. (36 лет) допустимы — возраст не проверяется.
  @Test
  void eliteGroupAcceptsAnyBirthYear() {
    assertDoesNotThrow(() -> validator.validate("Зубов Сергей", AgeGenderGroup.M21, 2007, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Зубов Сергей", AgeGenderGroup.M21, 2005, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Зубов Сергей", AgeGenderGroup.M21, 2004, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Зубов Сергей", AgeGenderGroup.M21, 1990, COMPETITION_YEAR));
  }

  // Ж21: то же, что у М21 — ограничения по возрасту нет.
  @Test
  void eliteWomenGroupAcceptsAnyBirthYear() {
    assertDoesNotThrow(() -> validator.validate("Смирнова Мария", AgeGenderGroup.W21, 2007, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Смирнова Мария", AgeGenderGroup.W21, 1985, COMPETITION_YEAR));
  }

  // Ж20: 2026 − 20 = 2006, с допуском 2005. Допустим 2005 и 2006 и младше; 2004 — недопустим
  // (то же правило «не старше», что у М20).
  @Test
  void womenGroup20BoundaryIsInclusiveWithOneYearTolerance() {
    assertDoesNotThrow(() -> validator.validate("Смирнова Мария", AgeGenderGroup.W20, 2005, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Смирнова Мария", AgeGenderGroup.W20, 2006, COMPETITION_YEAR));
    assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Смирнова Мария", AgeGenderGroup.W20, 2004, COMPETITION_YEAR));
  }

  // М35: 2026 − 35 = 1991, с допуском 1992. Группа «нельзя моложе»: допустим 1992 (34 года) и старше;
  // 1993 — 33 года, на два года моложе группы, недопустим.
  @Test
  void veteranGroupBoundaryIsInclusiveWithOneYearTolerance() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGenderGroup.M35, 1992, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGenderGroup.M35, 1980, COMPETITION_YEAR));
    assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Иванов Иван", AgeGenderGroup.M35, 1993, COMPETITION_YEAR));
  }

  // Ж18: 2026 − 18 = 2008, граница с допуском 2007. Год 2005 (на три года старше границы) недопустим;
  // ошибка на русском с именем, группой и допустимым годом рождения.
  @Test
  void errorMessageNamesParticipantGroupAndAllowedBirthYear() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Петрова Анна", AgeGenderGroup.W18, 2005, COMPETITION_YEAR));

    assertTrue(error.getMessage().contains("Петрова Анна"));
    assertTrue(error.getMessage().contains("Ж18"));
    assertTrue(error.getMessage().contains("2005"));
    assertTrue(error.getMessage().contains("2007"));
  }

  // М20 с годом 2004: сообщение должно говорить «2005 год рождения и младше» — граница с учётом допуска.
  @Test
  void youngGroupErrorMessageSaysBirthYearAndYounger() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Сидоров Олег", AgeGenderGroup.M20, 2004, COMPETITION_YEAR));

    assertTrue(error.getMessage().contains("2005 год рождения и младше"), error.getMessage());
  }

  // М35 с годом 1993: сообщение должно говорить «1992 год рождения и старше», так как для групп от 35 лет нельзя быть моложе.
  @Test
  void veteranErrorMessageSaysBirthYearAndOlder() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Сидоров Олег", AgeGenderGroup.M35, 1993, COMPETITION_YEAR));

    assertTrue(error.getMessage().contains("1992 год рождения и старше"), error.getMessage());
  }

  // Год рождения не распознан при разборе протокола: проверить соответствие нельзя, поэтому проверка пропускается.
  @Test
  void unknownBirthYearIsNotValidated() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGenderGroup.M18, null, COMPETITION_YEAR));
  }
}
