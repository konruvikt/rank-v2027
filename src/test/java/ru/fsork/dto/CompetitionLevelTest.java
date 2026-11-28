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

  // Коэффициенты статуса из раздела 4.2: шкала от 0,85 у первенства спортивной школы до 1,10 у клубного кубка.
  // Коэффициенты уровней из CompetitionLevel: Первенство спортивной школы 0,90, Петрозаводск 0,95, Карелия 1,00,
  // Онежская весна 1,05, СЗФО 1,10, Клубный кубок Карелии 1,20.
  @Test
  void statusCoefficientsMatchReadmeScale() {
    assertCoefficient(CompetitionLevel.PRIMARY_SPORT_SCHOOL, "0.90");
    assertCoefficient(CompetitionLevel.PETROZAVODSK_CHAMPIONSHIP, "0.95");
    assertCoefficient(CompetitionLevel.KARELIA_CHAMPIONSHIP, "1.00");
    assertCoefficient(CompetitionLevel.ONEGO_SPRING, "1.05");
    assertCoefficient(CompetitionLevel.NORTHWEST_FEDERAL_DISTRICT, "1.10");
    assertCoefficient(CompetitionLevel.KARELIA_CLUB_CUP, "1.20");
  }

  private static void assertCoefficient(CompetitionLevel level, String expected) {
    assertEquals(0, new BigDecimal(expected).compareTo(level.statusCoefficient()), level.name());
  }
}
