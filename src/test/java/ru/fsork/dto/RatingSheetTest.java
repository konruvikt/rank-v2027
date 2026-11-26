package ru.fsork.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class RatingSheetTest {

  // Лист пола MALE принимает только участников мужских групп. Участница группы W18 в мужской лист не попадает.
  @Test
  void rejectsEntryOfAnotherGenderWithRussianMessage() {
    RatingEntry woman = new RatingEntry("w1", "Имя", "Фамилия", 2000, "Команда", AgeGenderGroup.W18, new BigDecimal("50"));

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> new RatingSheet(RatingSeries.FOREST, Gender.MALE, List.of(woman)));

    assertEquals("Участник «Фамилия Имя» из группы W18 не относится к листу ранга мужчин", error.getMessage());
  }

  // Мужской лист с мужчиной из группы M18 создаётся без ошибок, записи сохраняются в том же порядке.
  @Test
  void acceptsEntriesOfItsOwnGender() {
    RatingEntry man = new RatingEntry("m1", "Имя", "Фамилия", 2000, "Команда", AgeGenderGroup.M18, new BigDecimal("50"));

    RatingSheet sheet = new RatingSheet(RatingSeries.FOREST, Gender.MALE, List.of(man));

    assertEquals(List.of(man), sheet.entries());
  }
}
