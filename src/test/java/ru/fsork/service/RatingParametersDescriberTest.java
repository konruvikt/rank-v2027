package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.RatingParameter;
import ru.fsork.dto.StartType;

class RatingParametersDescriberTest {

  // Порядок строк на листе «Метаданные»: сначала ТР, окно и формула Ri, затем доли и коэффициенты, в конце S и N.
  @Test
  void describesCommonParametersInFixedOrder() {
    List<RatingParameter> parameters = RatingParametersDescriber.describe(
        CompetitionLevel.PRIMARY_SPORT_SCHOOL, StartType.SEPARATE, 3);

    assertEquals(List.of(
        "Формула текущего ранга (ТР)",
        "Размер окна",
        "Количество стартов-в-зачёт",
        "Ранг соревнования участника (Ri)",
        "max(t_сравнит / t_участника)",
        "Лучших финишировавших для t_сравнит",
        "Формула ранга соревнования (Rсор)",
        "Лучших участников для Rсор",
        "Коэффициент статуса соревнования",
        "Коэффициент типа старта k",
        "S",
        "N"),
        parameters.stream().map(RatingParameter::label).toList());
  }

  // Уровень 0.85, раздельный старт (k = 0.15), окно 10 стартов, в окне 3 старта: в зачёт идут ⌈0,5 × 3⌉ = 2 старта.
  // Количество лучших для Rсор по числу участников указывается строкой «от 2 участников — 2; ...».
  @Test
  void valuesMatchLevelStartTypeAndConfig() {
    Map<String, String> values = valuesOf(CompetitionLevel.PRIMARY_SPORT_SCHOOL, StartType.SEPARATE, 3);

    assertEquals("10", values.get("Размер окна"));
    assertEquals("2", values.get("Количество стартов-в-зачёт"));
    assertEquals("1.1", values.get("max(t_сравнит / t_участника)"));
    assertEquals("от 2 участников — 2; от 3 участников — 3; от 5 участников — 4; от 7 участников — 5",
        values.get("Лучших финишировавших для t_сравнит"));
    assertEquals("от 2 участников — 2; от 4 участников — 3; от 6 участников — 4; от 8 участников — 5",
        values.get("Лучших участников для Rсор"));
    assertEquals("0.85", values.get("Коэффициент статуса соревнования"));
    assertEquals("0.15", values.get("Коэффициент типа старта k"));
  }

  // Общий старт (k = 0.30) и уровень «Клубный кубок Карелии» (коэффициент 1.10).
  @Test
  void massStartAndClubCupLevelAreDescribed() {
    Map<String, String> values = valuesOf(CompetitionLevel.KARELIA_CLUB_CUP, StartType.MASS, 1);

    assertEquals("1.10", values.get("Коэффициент статуса соревнования"));
    assertEquals("0.30", values.get("Коэффициент типа старта k"));
  }

  // Один старт в окне: ⌈0,5 × 1⌉ = 1, но в зачёте всегда не меньше одного старта.
  @Test
  void singleStartInWindowGivesOneStartInCount() {
    Map<String, String> values = valuesOf(CompetitionLevel.PRIMARY_SPORT_SCHOOL, StartType.SEPARATE, 1);

    assertEquals("1", values.get("Количество стартов-в-зачёт"));
  }

  // Формула Ri из раздела 3 README: (t_сравнит / t_участника) × Rсор × (1 − k × ((S − 1) / (N − 1))).
  // S — место участника, N — число участников группы.
  @Test
  void riFormulaAndVariablesAreWrittenAsInReadme() {
    Map<String, String> values = valuesOf(CompetitionLevel.PRIMARY_SPORT_SCHOOL, StartType.SEPARATE, 3);

    assertEquals("Ri = (t_сравнит / t_участника) × Rсор × (1 − k × ((S − 1) / (N − 1)))",
        values.get("Ранг соревнования участника (Ri)"));
    assertEquals("место участника", values.get("S"));
    assertEquals("общее количество участников группы (без снятых и не стартовавших)", values.get("N"));
  }

  private static Map<String, String> valuesOf(CompetitionLevel level, StartType startType, int startsInWindow) {
    return RatingParametersDescriber.describe(level, startType, startsInWindow).stream()
        .collect(Collectors.toMap(RatingParameter::label, RatingParameter::value));
  }
}
