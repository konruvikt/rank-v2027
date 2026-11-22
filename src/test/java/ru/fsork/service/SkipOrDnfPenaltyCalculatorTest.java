package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.config.RatingConfig;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;

class SkipOrDnfPenaltyCalculatorTest {

  private final SkipOrDnfPenaltyCalculator calculator = new SkipOrDnfPenaltyCalculator();

  // ТР_стар = 50, β = 0,02: ТР_нов = 50 × (1 − 0,02) = 49,00.
  @Test
  void currentRankIsReducedByPenaltyForParticipant() {
    RatingSheet sheet = sheet(rating("p1", "50"));

    BigDecimal result = calculator.calculate("p1", sheet);

    assertEquals(new BigDecimal("49.00"), result);
  }

  // Penalty применяется только к участнику с указанным id, остальные записи не меняются.
  @Test
  void onlyRequestedParticipantIsAffected() {
    RatingSheet sheet = sheet(rating("p1", "50"), rating("p2", "80"));

    BigDecimal result = calculator.calculate("p2", sheet);

    assertEquals(new BigDecimal("78.40"), result);
  }

  // ТР_стар = 33,33, β = 0,02: 33,33 × 0,98 = 32,6634 → округление до двух знаков: 32,66.
  @Test
  void resultIsRoundedToTwoDecimalPlaces() {
    RatingSheet sheet = sheet(rating("p1", "33.33"));

    BigDecimal result = calculator.calculate("p1", sheet);

    assertEquals(new BigDecimal("32.66"), result);
  }

  // Участник без ТР в листе рейтинга не может быть оштрафован: сообщаем об этом понятной ошибкой.
  @Test
  void unknownParticipantIsRejectedWithRussianMessage() {
    RatingSheet sheet = sheet(rating("p1", "50"));

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> calculator.calculate("missing", sheet));

    assertEquals("Участник с идентификатором «missing» не найден в листе рейтинга", exception.getMessage());
  }

  @Test
  void nullParticipantIdIsRejected() {
    RatingSheet sheet = sheet(rating("p1", "50"));

    assertThrows(NullPointerException.class, () -> calculator.calculate(null, sheet));
  }

  @Test
  void nullRatingSheetIsRejected() {
    assertThrows(NullPointerException.class, () -> calculator.calculate("p1", null));
  }

  private static RatingSheet sheet(RatingEntry... entries) {
    return new RatingSheet(RatingSeries.FOREST, Gender.MALE, List.of(entries));
  }

  private static RatingEntry rating(String id, String currentRank) {
    return new RatingEntry(id, "Имя", "Фамилия", 2000, "Лидер", AgeGroup.M18, new BigDecimal(currentRank));
  }
}
