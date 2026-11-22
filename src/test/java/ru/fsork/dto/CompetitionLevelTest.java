package ru.fsork.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class CompetitionLevelTest {

  // Раздел 4.2 README: уровни идут в порядке таблицы, номер в меню совпадает с порядковым номером уровня.
  // Первый уровень — «Первенство спортивной школы», последний — «Чемпионат и Первенство СЗФО».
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
        "Клубный кубок Карелии",
        "Чемпионат и Первенство СЗФО"), names);
  }

  // Коэффициенты статуса из таблицы раздела 4.2: 1% = 0,01 у первенства спортивной школы,
  // 3% = 0,03 у городских и республиканских стартов, 6% = 0,06 у клубного кубка и СЗФО.
  @Test
  void statusCoefficientsMatchReadmeTable() {
    assertCoefficient(CompetitionLevel.PRIMARY_SPORT_SCHOOL, "0.01");
    assertCoefficient(CompetitionLevel.PETROZAVODSK_CHAMPIONSHIP, "0.03");
    assertCoefficient(CompetitionLevel.KARELIA_CHAMPIONSHIP, "0.03");
    assertCoefficient(CompetitionLevel.ONEGO_SPRING, "0.03");
    assertCoefficient(CompetitionLevel.KARELIA_CLUB_CUP, "0.06");
    assertCoefficient(CompetitionLevel.NORTHWEST_FEDERAL_DISTRICT, "0.06");
  }

  private static void assertCoefficient(CompetitionLevel level, String expected) {
    assertEquals(0, new BigDecimal(expected).compareTo(level.statusCoefficient()), level.name());
  }
}
