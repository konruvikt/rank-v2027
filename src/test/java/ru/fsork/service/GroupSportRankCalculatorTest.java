package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.SportRank;

class GroupSportRankCalculatorTest {

  private final GroupSportRankCalculator calculator = new GroupSportRankCalculator();

  // Баллы разрядов (README 4.2): 1Ю = 15, 3 = 25, МС = 80. Участник без разряда даёт 0 баллов.
  // В среднем учитываются финишировавшие и снятые (DNF), не стартовавшие (DID_NOT_START) — нет.
  // M21: (15 + 25 + 0 + 80) / 4 = 120 / 4 = 30,00. ЗМС (100) у не стартовавшего в расчёт не входит.
  @Test
  void averageCountsFinishersAndWithdrawnAndSkipsDidNotStart() {
    GroupResults group = new GroupResults(AgeGenderGroup.M21, List.of(
        finished("a", SportRank.FIRST_YOUTH),
        finished("b", SportRank.THIRD),
        finished("c", null),
        withdrawn("d", SportRank.MS),
        participant("e", SportRank.ZMS, ParticipantStatus.DID_NOT_START)));

    assertEquals(new BigDecimal("30.00"), calculator.averagesOf(List.of(group)).get(AgeGenderGroup.M21));
  }

  // Каждая возрастная группа считается отдельно: M21 — один разряд «1» (50 баллов), W21 — МС (80) и без разряда (0),
  // средний балл W21 = (80 + 0) / 2 = 40,00.
  @Test
  void eachGroupIsAveragedSeparately() {
    List<GroupResults> groups = List.of(
        new GroupResults(AgeGenderGroup.M21, List.of(finished("a", SportRank.FIRST))),
        new GroupResults(AgeGenderGroup.W21, List.of(finished("b", SportRank.MS), finished("c", null))));

    Map<AgeGenderGroup, BigDecimal> averages = calculator.averagesOf(groups);

    assertEquals(new BigDecimal("50.00"), averages.get(AgeGenderGroup.M21));
    assertEquals(new BigDecimal("40.00"), averages.get(AgeGenderGroup.W21));
  }

  // Округление до сотых по правилу HALF_UP: два разряда «1» (по 50) и «3» (25) дают сумму 50 + 50 + 25 = 125,
  // 125 / 3 = 41,6666… → 41,67.
  @Test
  void averageIsRoundedToTwoDecimals() {
    GroupResults group = new GroupResults(AgeGenderGroup.M35, List.of(
        finished("a", SportRank.FIRST),
        finished("b", SportRank.FIRST),
        finished("c", SportRank.THIRD)));

    assertEquals(new BigDecimal("41.67"), calculator.averagesOf(List.of(group)).get(AgeGenderGroup.M35));
  }

  // Группа, где все не стартовали, в результат не попадает: среднего у неё нет.
  @Test
  void groupWithoutStartedParticipantsHasNoAverage() {
    GroupResults group = new GroupResults(AgeGenderGroup.M35, List.of(
        participant("a", SportRank.MS, ParticipantStatus.DID_NOT_START)));

    assertFalse(calculator.averagesOf(List.of(group)).containsKey(AgeGenderGroup.M35));
  }

  private static ParticipantResult finished(String id, SportRank sportRank) {
    return new ParticipantResult(id, "Иван", "Иванов", 2005, "Лидер", sportRank, ParticipantStatus.FINISHED, 1,
        Duration.ofSeconds(600));
  }

  private static ParticipantResult withdrawn(String id, SportRank sportRank) {
    return participant(id, sportRank, ParticipantStatus.DNF);
  }

  private static ParticipantResult participant(String id, SportRank sportRank, ParticipantStatus status) {
    return new ParticipantResult(id, "Иван", "Иванов", 2005, "Лидер", sportRank, status, null, null);
  }
}
