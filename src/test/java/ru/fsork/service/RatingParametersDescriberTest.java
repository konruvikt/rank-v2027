package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.RatingMetadata;
import ru.fsork.dto.RatingParameter;
import ru.fsork.dto.RatingTable;
import ru.fsork.dto.StartType;

class RatingParametersDescriberTest {

  // Порядок блоков на листе «Метаданные»: сначала все параметры, затем все таблицы. Таблица опознаётся по первому
  // названию столбца, заголовка у таблицы нет.
  @Test
  void describesCommonParametersThenTablesInFixedOrder() {
    List<RatingMetadata> blocks = RatingParametersDescriber.describe(
        CompetitionLevel.PRIMARY_SPORT_SCHOOL, StartType.SEPARATE, 3);

    assertEquals(List.of(
        "Формула текущего ранга (ТР)",
        "Размер окна",
        "Количество стартов-в-зачёт",
        "Ранг соревнования участника (Ri)",
        "max(t_сравнит / t_участника)",
        "Формула ранга соревнования (Rсор)",
        "Коэффициент статуса соревнования",
        "Коэффициент типа старта k",
        "S",
        "N",
        "Участников с результатом (без снятых)",
        "Стартовавших участников (с результатом и снятых)",
        "Уровни соревнования",
        "Возрастные группы",
        "Разряды"),
        titlesOf(blocks));
  }

  // Уровень «Первенство спортивной школы» имеет коэффициент 0.90 (энам CompetitionLevel), раздельный старт (k = 0.15),
  // окно 10 стартов, в окне 3 старта: в зачёт идут ⌈0,5 × 3⌉ = 2 старта.
  @Test
  void valuesMatchLevelStartTypeAndConfig() {
    Map<String, String> values = valuesOf(CompetitionLevel.PRIMARY_SPORT_SCHOOL, StartType.SEPARATE, 3);

    assertEquals("10", values.get("Размер окна"));
    assertEquals("2", values.get("Количество стартов-в-зачёт"));
    assertEquals("1.1", values.get("max(t_сравнит / t_участника)"));
    assertEquals("0.90", values.get("Коэффициент статуса соревнования"));
    assertEquals("0.15", values.get("Коэффициент типа старта k"));
  }

  // Общий старт (k = 0.30) и уровень «Клубный кубок Карелии» (коэффициент 1.20).
  @Test
  void massStartAndClubCupLevelAreDescribed() {
    Map<String, String> values = valuesOf(CompetitionLevel.KARELIA_CLUB_CUP, StartType.MASS, 1);

    assertEquals("1.20", values.get("Коэффициент статуса соревнования"));
    assertEquals("0.30", values.get("Коэффициент типа старта k"));
  }

  // Один старт в окне: ⌈0,5 × 1⌉ = 1 — округление вверх даёт минимум один старт в зачёте.
  @Test
  void singleStartInWindowGivesOneStartInCount() {
    Map<String, String> values = valuesOf(CompetitionLevel.PRIMARY_SPORT_SCHOOL, StartType.SEPARATE, 1);

    assertEquals("1", values.get("Количество стартов-в-зачёт"));
  }

  // Формула Ri из раздела 3 README: (t_сравнит / t_участника) × Rсор × (1 − k × ((S − 1) / (N − 1))).
  // Формула Ri из раздела 3 README: (t_сравнит / t_участника) × Rсор × (1 − k × ((S − 1) / (N − 1))).
  // S — место участника, N — число участников с результатом (без снятых и не стартовавших).
  @Test
  void riFormulaAndVariablesAreWrittenAsInReadme() {
    Map<String, String> values = valuesOf(CompetitionLevel.PRIMARY_SPORT_SCHOOL, StartType.SEPARATE, 3);

    assertEquals("Ri = (t_сравнит / t_участника) × Rсор × (1 − k × ((S − 1) / (N − 1)))",
        values.get("Ранг соревнования участника (Ri)"));
    assertEquals("место участника", values.get("S"));
    assertEquals("количество участников с результатом (без снятых и не стартовавших)", values.get("N"));
  }

  // Таблица t_сравнит по числу участников с результатом (application.yml: 2→2, 3→3, 5→4, 7→5). Строки от 2 до 7,
  // где значение перестаёт меняться: при 4 участниках берётся ключ 3 (3 лучших), при 6 — ключ 5 (4 лучших).
  // Последняя строка при 7 подписана «7 и более»: при 7 и больше действуют 5 лучших.
  // Множество — участники с результатом, без снятых: подпись таблицы называет его текстом, без обозначения N.
  @Test
  void comparativeTimeTableListsEveryParticipantCountUntilValueStops() {
    RatingTable table = tableOf(CompetitionLevel.PRIMARY_SPORT_SCHOOL, "Участников с результатом (без снятых)");

    assertEquals(List.of("Участников с результатом (без снятых)", "Лучших для t_сравнит"), table.headers());
    assertEquals(List.of(
        List.of("2", "2"),
        List.of("3", "3"),
        List.of("4", "3"),
        List.of("5", "4"),
        List.of("6", "4"),
        List.of("7 и более", "5")),
        table.rows());
  }

  // Таблица Rсор по числу стартовавших (с результатом и снятых; application.yml: 2→2, 4→3, 6→4, 8→5). Строки от 2 до 8:
  // при 3 действует ключ 2 (2 лучших), при 5 — ключ 4 (3 лучших). Последняя строка при 8 подписана «8 и более»:
  // при 8 и больше действуют 5 лучших. Не стартовавшие в этот расчёт не входят.
  @Test
  void competitionRankTableListsEveryParticipantCountUntilValueStops() {
    RatingTable table = tableOf(CompetitionLevel.PRIMARY_SPORT_SCHOOL, "Стартовавших участников (с результатом и снятых)");

    assertEquals(List.of("Стартовавших участников (с результатом и снятых)", "Лучших для Rсор"), table.headers());
    assertEquals(List.of(
        List.of("2", "2"),
        List.of("3", "2"),
        List.of("4", "3"),
        List.of("5", "3"),
        List.of("6", "4"),
        List.of("7", "4"),
        List.of("8 и более", "5")),
        table.rows());
  }

  // Таблица уровней соревнований: все уровни из энама с коэффициентом. Отметки применённого уровня нет.
  @Test
  void levelTableListsAllLevels() {
    RatingTable table = tableOf(CompetitionLevel.KARELIA_CLUB_CUP, "Уровни соревнования");

    assertEquals(List.of("Уровни соревнования", "Коэффициент статуса"), table.headers());
    assertEquals(List.of("Первенство спортивной школы", "0.90"), table.rows().get(0));
    assertEquals(List.of("Клубный кубок Карелии", "1.20"), table.rows().get(5));
    assertEquals(CompetitionLevel.values().length, table.rows().size());
  }

  // Таблица возрастных групп: группа 10 лет — ранг по умолчанию 10 и порог 4 (AgeGroup.AGE_10);
  // группа 21А записывается как «21А» (кириллица, как в колонке «Группа»).
  @Test
  void ageGroupTableListsDefaultRankAndThresholdForEveryAgeGroup() {
    RatingTable table = tableOf(CompetitionLevel.PRIMARY_SPORT_SCHOOL, "Возрастные группы");

    assertEquals(List.of("Возрастные группы", "Ранг по умолчанию", "Порог среднего балла разрядов для применения ранга по умолчанию"), table.headers());
    assertEquals(List.of("10", "10", "4"), table.rows().get(0));
    assertEquals(List.of("21", "85", "70"), table.rows().get(6));
    assertEquals(List.of("21А", "75", "55"), table.rows().get(7));
    assertEquals(18, table.rows().size());
  }

  // Таблица баллов разрядов: ЗМС — 100 баллов, 3Ю — 5 баллов (SportRank).
  @Test
  void sportRankTableListsPointsOfEveryRank() {
    RatingTable table = tableOf(CompetitionLevel.PRIMARY_SPORT_SCHOOL, "Разряды");

    assertEquals(List.of("Разряды", "Баллы"), table.headers());
    assertEquals(List.of("ЗМС", "100"), table.rows().get(0));
    assertEquals(List.of("1", "50"), table.rows().get(4));
    assertEquals(List.of("3Ю", "5"), table.rows().get(9));
    assertEquals(10, table.rows().size());
  }

  private static List<String> titlesOf(List<RatingMetadata> blocks) {
    return blocks.stream()
        .map(block -> switch (block) {
          case RatingParameter parameter -> parameter.label();
          case RatingTable table -> table.headers().get(0);
        })
        .toList();
  }

  private static RatingTable tableOf(CompetitionLevel level, String firstHeader) {
    return RatingParametersDescriber.describe(level, StartType.SEPARATE, 3).stream()
        .filter(RatingTable.class::isInstance)
        .map(RatingTable.class::cast)
        .filter(table -> table.headers().get(0).equals(firstHeader))
        .findFirst()
        .orElseThrow();
  }

  private static Map<String, String> valuesOf(CompetitionLevel level, StartType startType, int startsInWindow) {
    return RatingParametersDescriber.describe(level, startType, startsInWindow).stream()
        .filter(RatingParameter.class::isInstance)
        .map(RatingParameter.class::cast)
        .collect(Collectors.toMap(RatingParameter::label, RatingParameter::value));
  }
}