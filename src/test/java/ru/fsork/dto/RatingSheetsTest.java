package ru.fsork.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class RatingSheetsTest {

  private static final RatingEntry MAN_M18 = entry("p1", AgeGenderGroup.M18, "100");
  private static final RatingEntry MAN_M16 = entry("p2", AgeGenderGroup.M16, "50");
  private static final RatingEntry WOMAN_W18 = entry("w1", AgeGenderGroup.W18, "40");

  // Записи делятся по полу: в мужской лист попадают p1 (M18) и p2 (M16) в исходном порядке, в женский — w1 (W18).
  @Test
  void ofSplitsEntriesByGenderKeepingOrder() {
    RatingSheets sheets = RatingSheets.of(RatingSeries.FOREST, List.of(MAN_M18, WOMAN_W18, MAN_M16));

    assertEquals(List.of(MAN_M18, MAN_M16), sheets.sheetOf(Gender.MALE).entries());
    assertEquals(List.of(WOMAN_W18), sheets.sheetOf(Gender.FEMALE).entries());
    assertEquals(RatingSeries.FOREST, sheets.series());
  }

  // Если женщин в зачёте нет, женский лист всё равно существует, но пуст.
  @Test
  void ofCreatesEmptySheetForGenderWithoutParticipants() {
    RatingSheets sheets = RatingSheets.of(RatingSeries.PARK, List.of(MAN_M18));

    assertEquals(List.of(), sheets.sheetOf(Gender.FEMALE).entries());
  }

  // entries() возвращает записи обоих листов: сначала мужские, затем женские. Для проверок по всему рангу.
  @Test
  void entriesReturnsMaleThenFemaleEntries() {
    RatingSheets sheets = RatingSheets.of(RatingSeries.FOREST, List.of(WOMAN_W18, MAN_M18));

    assertEquals(List.of(MAN_M18, WOMAN_W18), sheets.entries());
  }

  // Мужской лист с полом FEMALE нарушает контракт пары листов: сообщаем понятной ошибкой.
  @Test
  void sheetWithWrongGenderIsRejectedWithRussianMessage() {
    RatingSheet femaleAsMale = new RatingSheet(RatingSeries.FOREST, Gender.FEMALE, List.of());
    RatingSheet women = new RatingSheet(RatingSeries.FOREST, Gender.FEMALE, List.of());

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> new RatingSheets(femaleAsMale, women));

    assertEquals("Листы ранга должны соответствовать полу: мужской лист — MALE, женский — FEMALE",
        error.getMessage());
  }

  // Листы мужчин и женщин должны относиться к одному зачёту: иначе ранг собран из разных зачётов.
  @Test
  void sheetsOfDifferentSeriesAreRejectedWithRussianMessage() {
    RatingSheet men = new RatingSheet(RatingSeries.FOREST, Gender.MALE, List.of());
    RatingSheet women = new RatingSheet(RatingSeries.PARK, Gender.FEMALE, List.of());

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> new RatingSheets(men, women));

    assertEquals("Листы мужчин и женщин относятся к разным зачётам", error.getMessage());
  }

  private static RatingEntry entry(String id, AgeGenderGroup group, String rank) {
    return new RatingEntry(id, "Имя", "Фамилия", 2000, "Команда", group, new BigDecimal(rank));
  }
}
