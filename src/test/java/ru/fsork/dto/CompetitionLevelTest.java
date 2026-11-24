package ru.fsork.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class CompetitionLevelTest {

  // Раздел 4.2 README: уровни идут в порядке таблицы.
  // Первый уровень — «Первенство спортивной школы», последний — «Клубный кубок Карелии».
  @Test
  void levelsAreListedInReadmeOrder() {
    List<String> names = Arrays.stream(CompetitionLevel.values())
        .map(CompetitionLevel::russianName)
        .toList();

    assertEquals(List.of(
        "Первенство спортивной школы",
        "Чемпионат и первенство г. Петрозаводска",
        "Чемпионат и первенство Республики Карелия",
        "Онежская весна",
        "Чемпионат и Первенство СЗФО",
        "Клубный кубок Карелии"), names);
  }

  // Коэффициенты статуса из раздела 4.2: шкала от 0,75 у первенства спортивной школы до 1,00 у клубного кубка.
  // Средние уровни: Петрозаводск 0,80, Республика Карелия 0,85, Онежская весна 0,90, СЗФО 0,95 (значения из CompetitionLevel).
  @Test
  void statusCoefficientsMatchReadmeScale() {
    assertCoefficient(CompetitionLevel.PRIMARY_SPORT_SCHOOL, "0.75");
    assertCoefficient(CompetitionLevel.PETROZAVODSK_CHAMPIONSHIP, "0.80");
    assertCoefficient(CompetitionLevel.KARELIA_CHAMPIONSHIP, "0.85");
    assertCoefficient(CompetitionLevel.ONEGO_SPRING, "0.90");
    assertCoefficient(CompetitionLevel.NORTHWEST_FEDERAL_DISTRICT, "0.95");
    assertCoefficient(CompetitionLevel.KARELIA_CLUB_CUP, "1.00");
  }

  private static void assertCoefficient(CompetitionLevel level, String expected) {
    assertEquals(0, new BigDecimal(expected).compareTo(level.statusCoefficient()), level.name());
  }
}
