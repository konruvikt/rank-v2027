package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGroup;

// Проверка для соревнований 2026 года.
// Группы до 20 лет включительно: цифра — максимальный возраст, допустим год рождения 2026 − возраст и младше,
// то есть год рождения не раньше 2026 − возраст. Группы 21+: цифра — минимальный возраст, допустим год рождения
// не позже 2026 − возраст.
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

  // М21: 2026 − 21 = 2005. Допустим 2005 и старше (год рождения не больше 2005); 2006 — ещё 20 лет, недопустим.
  @Test
  void eliteGroupAcceptsBirthYearOfExactAgeAndOlder() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGroup.M21, 2005, COMPETITION_YEAR));
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGroup.M21, 1990, COMPETITION_YEAR));
    assertThrows(IllegalArgumentException.class,
        () -> validator.validate("Иванов Иван", AgeGroup.M21, 2006, COMPETITION_YEAR));
  }

  // М35: 2026 − 35 = 1991. Допустим 1991 и старше; 1992 — 34 года, недопустим.
  @Test
  void veteranGroupBoundaryIsInclusive() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGroup.M35, 1991, COMPETITION_YEAR));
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

  // Год рождения не распознан при разборе протокола: проверить соответствие нельзя, поэтому проверка пропускается.
  @Test
  void unknownBirthYearIsNotValidated() {
    assertDoesNotThrow(() -> validator.validate("Иванов Иван", AgeGroup.M18, null, COMPETITION_YEAR));
  }
}
