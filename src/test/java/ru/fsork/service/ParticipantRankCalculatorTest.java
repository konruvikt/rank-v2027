package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RankCalculationDetails;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.SportRank;

class ParticipantRankCalculatorTest {

  private static final BigDecimal SEPARATE_START_K = new BigDecimal("0.15");
  private static final BigDecimal MASS_START_K = new BigDecimal("0.30");

  // Коэффициент статуса 1,00 (клубный кубок): Rсор = средний ТР без поправки уровня.
  private static final BigDecimal STATUS_COEFFICIENT = new BigDecimal("1.00");

  private final ParticipantRankCalculator calculator = new ParticipantRankCalculator();

  // Один стартовавший финишёр: Rсор и формула Ri не применяются. Ri = неприведённый ТР p1 из листа предыдущего старта = 25,00.
  // Нормированный ТР листа (80,00) в Ri не используется.
  @Test
  void singleFinisherKeepsUnadjustedPreviousRank() {
    GroupResults group = group(AgeGenderGroup.M12, List.of(finished("p1", 1, 600)));

    List<RatingEntry> result = calculator.calculate(group, sheetWithRaw("p1", AgeGenderGroup.M12, "80", "25"),
        SEPARATE_START_K, STATUS_COEFFICIENT);

    assertEquals(1, result.size());
    assertRank(new BigDecimal("25.00"), result.get(0));
    assertNull(result.get(0).calculationDetails());
  }

  // Коэффициент статуса не применяется к Ri одиночного финишёра: Ri = неприведённый ТР = 100,00, а не 100 × 0,70 = 70,00.
  @Test
  void singleFinisherIgnoresStatusCoefficient() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600)));

    List<RatingEntry> result = calculator.calculate(group, sheetWithRaw("p1", AgeGenderGroup.M18, "100", "100"),
        SEPARATE_START_K, new BigDecimal("0.70"));

    assertRank(new BigDecimal("100.00"), result.get(0));
  }

  // Финишёр с не стартовавшим: стартовавший один, поэтому Ri = неприведённый ТР = 42,00 (Rсор не считается).
  @Test
  void singleFinisherWithDidNotStartKeepsUnadjustedPreviousRank() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600),
        new ParticipantResult("dns", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DID_NOT_START, null, null)));

    List<RatingEntry> result = calculator.calculate(group, sheetWithRaw("p1", AgeGenderGroup.M18, "60", "42"),
        SEPARATE_START_K, STATUS_COEFFICIENT);

    assertEquals(1, result.size());
    assertRank(new BigDecimal("42.00"), result.get(0));
  }

  // Единственный стартовавший снятый (DNF): Ri не рассчитывается, записи в результате нет (в листе за старт Ri = 0).
  @Test
  void singleDnfGetsNoCompetitionRank() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(dnf("p1")));

    List<RatingEntry> result = calculator.calculate(group, sheetWithRaw("p1", AgeGenderGroup.M18, "100", "100"),
        SEPARATE_START_K, STATUS_COEFFICIENT);

    assertEquals(List.of(), result);
  }

  // Единственный финишёр без ранга в листе (новичок): Ri = ранг по умолчанию группы М18 = 65,00 (README 4, пункт 3:
  // средний ТР посчитать нельзя). Коэффициент статуса на него не действует, Rсор и формула не применяются.
  @Test
  void singleNewcomerGetsDefaultRankOfGroup() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600)));

    List<RatingEntry> result = calculator.calculate(group, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT);

    assertEquals(1, result.size());
    assertRank(new BigDecimal("65.00"), result.get(0));
  }

  // Единственный стартовавший финишёр группы Ж16 без ранга в листе: ранг по умолчанию Ж16 = 55,00 (таблица 4.3).
  @Test
  void singleNewcomerInWomenGroupGetsDefaultRankOfGroup() {
    GroupResults group = group(AgeGenderGroup.W16, List.of(finished("p1", 1, 600)));

    List<RatingEntry> result = calculator.calculate(group, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT);

    assertRank(new BigDecimal("55.00"), result.get(0));
  }

  // Единственный финишёр, который есть в листе, но без неприведённого ТР: Ri не записывается.
  @Test
  void singleFinisherWithoutRawRankInSheetGetsNoEntry() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600)));

    List<RatingEntry> result = calculator.calculate(group, sheetWithRaw("p1", AgeGenderGroup.M18, "80", null),
        SEPARATE_START_K, STATUS_COEFFICIENT);

    assertEquals(List.of(), result);
  }

  // Финишёр и снятый: стартовало двое, это не одиночный случай. N = 2 (снятый не считается, финишёр один → N принимается 2).
  // Rсор из таблицы для 18 лет = 65, t_сравнит = 600 с, S = 1 → Ri = 1 × 65 × 1 = 65,00.
  @Test
  void finisherWithDnfIsNotSingleAndUsesFormula() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600), dnf("p2")));

    List<RatingEntry> result = calculator.calculate(group, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT);

    assertEquals(1, result.size());
    assertRank(new BigDecimal("65.00"), result.get(0));
  }

  // В записи Ri переносятся год рождения, команда и разряд финишировавшего из протокола: 2010, «Лидер», КМС.
  // Ri здесь тот же, что выше: один финишёр, неприведённый ТР из листа = 25,00.
  @Test
  void ratingEntryKeepsBirthYearTeamAndSportRankOfFinisher() {
    ParticipantResult finisher = new ParticipantResult("p1", "Имя", "Фамилия", 2010, "Лидер", SportRank.KMS,
        ParticipantStatus.FINISHED, 1, Duration.ofSeconds(600));
    GroupResults group = group(AgeGenderGroup.M12, List.of(finisher));

    RatingEntry entry = calculator.calculate(group, sheetWithRaw("p1", AgeGenderGroup.M12, "25", "25"),
        SEPARATE_START_K, STATUS_COEFFICIENT).get(0);

    assertEquals(Integer.valueOf(2010), entry.birthYear());
    assertEquals("Лидер", entry.team());
    assertEquals(SportRank.KMS, entry.sportRank());
    assertRank(new BigDecimal("25.00"), entry);
  }


  // Два финишировавших: t_сравнит = среднее 2 лучших (оба) = (600 + 660) / 2 = 630, N = 2.
  // Лидер: 630/600 = 1,05 (не выше 1,1), S = 1 → 1,05 × 65 × 1 = 68,25.
  // Второй (S = 2, k = 0,15): 630/660 × 65 × (1 − 0,15 × 1/1) = 0,9545 × 65 × 0,85 = 52,74.
  @Test
  void placeOfParticipantReducesRankBySeparateStartCoefficient() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600), finished("p2", 2, 660)));

    List<RatingEntry> result = calculator.calculate(group, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT);

    assertRank(new BigDecimal("68.25"), find(result, "p1"));
    assertRank(new BigDecimal("52.74"), find(result, "p2"));
  }

  // То же, что выше, но общий старт (k = 0,30): 630/660 × 65 × (1 − 0,30) = 0,9545 × 65 × 0,70 = 43,43.
  @Test
  void massStartUsesStrongerPlaceReduction() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600), finished("p2", 2, 660)));

    List<RatingEntry> result = calculator.calculate(group, sheet(), MASS_START_K, STATUS_COEFFICIENT);

    assertRank(new BigDecimal("43.43"), find(result, "p2"));
  }

  // Пять финишировавших (5–6 → 4 лучших): t_сравнит = (600+610+620+630) / 4 = 615 (пятый, 640, не входит).
  // Первый множитель лидера = 615 / 600 = 1,025 (не выше 1,1).
  @Test
  void comparativeTimeUsesFourBestWhenFiveFinished() {
    List<ParticipantResult> participants = new ArrayList<>();
    for (int place = 1; place <= 5; place++) {
      participants.add(finished("p" + place, place, 590 + place * 10));
    }

    RatingEntry leader = find(calculator.calculate(group(AgeGenderGroup.M18, participants), sheet(),
        SEPARATE_START_K, STATUS_COEFFICIENT), "p1");

    assertEquals(615.0 / 600.0, leader.calculationDetails().timeRatio().doubleValue(), 1e-9);
  }

  // Семь финишировавших (7 и больше → 5 лучших): t_сравнит = (600+610+620+630+640) / 5 = 620 (шестой и седьмой не входят).
  // Первый множитель лидера = 620 / 600 = 1,0333.
  @Test
  void comparativeTimeUsesFiveBestWhenSevenFinished() {
    List<ParticipantResult> participants = new ArrayList<>();
    for (int place = 1; place <= 7; place++) {
      participants.add(finished("p" + place, place, 590 + place * 10));
    }

    RatingEntry leader = find(calculator.calculate(group(AgeGenderGroup.M18, participants), sheet(),
        SEPARATE_START_K, STATUS_COEFFICIENT), "p1");

    assertEquals(620.0 / 600.0, leader.calculationDetails().timeRatio().doubleValue(), 1e-9);
  }

  // Девять финишировавших (7 и больше → 5 лучших): t_сравнит = (600+610+620+630+640) / 5 = 620.
  // Лидер: 620/600 = 1,0333 (не выше 1,1), S = 1 → 1,0333 × 65 = 67,17.
  @Test
  void comparativeTimeUsesFiveBestWhenNineFinished() {
    List<ParticipantResult> participants = new ArrayList<>();
    for (int place = 1; place <= 9; place++) {
      participants.add(finished("p" + place, place, 590 + place * 10));
    }
    GroupResults group = group(AgeGenderGroup.M18, participants);

    List<RatingEntry> result = calculator.calculate(group, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT);

    assertRank(new BigDecimal("67.17"), find(result, "p1"));
  }

  // Не стартовавший и снятый не входят в N и не получают Ri: N = 2 и 2 лучших, поэтому у p2 такой же Ri, как без них: 52,74.
  @Test
  void didNotStartAndDnfAreExcludedFromCountAndResult() {
    List<ParticipantResult> participants = List.of(
        finished("p1", 1, 600),
        finished("p2", 2, 660),
        new ParticipantResult("dnf", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DNF, null, null),
        new ParticipantResult("dns", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DID_NOT_START, null, null));
    GroupResults group = group(AgeGenderGroup.M18, participants);

    List<RatingEntry> result = calculator.calculate(group, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT);

    assertEquals(2, result.size());
    assertRank(new BigDecimal("52.74"), find(result, "p2"));
  }

  // Rсор считается через CompetitionRankCalculator по ТР: участник p1 с ТР 42 → Rсор = 42 × 1,00 = 42,00.
  // Группа M10 (ранг из таблицы 10) — расчёт выше минимума. Два финишёра: t_сравнит = (600 + 660) / 2 = 630, p1 — лидер:
  // Ri = 630/600 × 42 × 1 = 1,05 × 42 = 44,10.
  @Test
  void comparativeRankIsTakenFromCompetitionRankCalculator() {
    GroupResults group = group(AgeGenderGroup.M10, List.of(finished("p1", 1, 600), finished("p2", 2, 660)));
    RatingSheet sheet = sheetWithRaw("p1", AgeGenderGroup.M10, "42", "42");

    List<RatingEntry> result = calculator.calculate(group, sheet, SEPARATE_START_K, STATUS_COEFFICIENT);

    assertRank(new BigDecimal("44.10"), find(result, "p1"));
  }

  // Коэффициент статуса 0,70 доходит до Ri: два финишёра, ТР лидера p1 = 100 → Rсор = 100 × 0,70 = 70,00;
  // t_сравнит = 630 с (2 лучших), 630/600 = 1,05, S = 1 → третий множитель 1, Ri = 1,05 × 70 = 73,50.
  @Test
  void statusCoefficientOfLevelReducesRankOfCompetitionRank() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600), finished("p2", 2, 660)));
    RatingSheet sheet = sheetWithRaw("p1", AgeGenderGroup.M18, "100", "100");

    List<RatingEntry> result = calculator.calculate(group, sheet, SEPARATE_START_K, new BigDecimal("0.70"));

    assertRank(new BigDecimal("73.50"), find(result, "p1"));
  }

  // Два финишёра, Rсор из таблицы (лист пуст): t_сравнит = (600 + 660) / 2 = 630 с (2 лучших), Rсор = 65,00.
  // Первый множитель для p2 = t_сравнит / t_участника = 630 / 660 = 0,9545.
  // Третий множитель для p2 (S = 2, N = 2) = 1 − k × (S − 1) / (N − 1) = 1 − 0,15 × 1 / 1 = 0,85.
  @Test
  void detailsExposeTimeRatioComparativeRankAndPlaceMultiplier() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600), finished("p2", 2, 660)));

    RankCalculationDetails details = find(calculator.calculate(group, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT),
        "p2").calculationDetails();

    assertEquals(630.0 / 660.0, details.timeRatio().doubleValue(), 1e-9);
    assertEquals(0, new BigDecimal("65.00").compareTo(details.comparativeRank()));
    assertEquals(0, new BigDecimal("0.85").compareTo(details.placeMultiplier()));
  }

  // Девять финишёров (7 и больше → 5 лучших): t_сравнит — среднее 5 лучших (600..640) = 620 с.
  // Для лидера (время 600 с) первый множитель = t_сравнит / t_участника = 620 / 600 = 1,0333.
  @Test
  void timeRatioUsesComparativeTimeOfBestAndParticipantTime() {
    List<ParticipantResult> participants = new ArrayList<>();
    for (int place = 1; place <= 9; place++) {
      participants.add(finished("p" + place, place, 590 + place * 10));
    }

    RankCalculationDetails details = find(calculator.calculate(group(AgeGenderGroup.M18, participants), sheet(),
        SEPARATE_START_K, STATUS_COEFFICIENT), "p1").calculationDetails();

    assertEquals(620.0 / 600.0, details.timeRatio().doubleValue(), 1e-9);
  }

  // Двадцать финишёров (7 и больше → 5 лучших, таблица rating.comparative-time): t_сравнит = среднее 5 лучших (600..640) = 620 с.
  // Лидер: 620/600 × 65 = 67,17.
  @Test
  void comparativeTimeUsesFiveBestWhenTwentyFinished() {
    List<ParticipantResult> participants = new ArrayList<>();
    for (int place = 1; place <= 20; place++) {
      participants.add(finished("p" + place, place, 590 + place * 10));
    }

    RatingEntry leader = find(calculator.calculate(group(AgeGenderGroup.M18, participants), sheet(),
        SEPARATE_START_K, STATUS_COEFFICIENT), "p1");

    assertEquals(620.0 / 600.0, leader.calculationDetails().timeRatio().doubleValue(), 1e-9);
    assertRank(new BigDecimal("67.17"), leader);
  }

  // Четыре финишёра (4 → 3 лучших): t_сравнит = (400 + 600 + 600) / 3 = 533,33 с.
  // Первый множитель лидера = 533,33 / 400 = 1,3333, но он ограничен максимумом 1,1 из application.yml.
  // Rсор из таблицы для 18 лет = 65, S = 1 → Ri = 1,1 × 65 × 1 = 71,50 (без ограничения было бы 86,67).
  @Test
  void timeRatioIsCappedAtMaxFromConfig() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 400), finished("p2", 2, 600),
        finished("p3", 3, 600), finished("p4", 4, 600)));

    RatingEntry leader = find(calculator.calculate(group, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT), "p1");

    assertEquals(0, new BigDecimal("1.1").compareTo(leader.calculationDetails().timeRatio()));
    assertRank(new BigDecimal("71.50"), leader);
  }

  // Три финишёра, k = 0,15, N = 3: S = 1 → 1 − 0 = 1; S = 2 → 1 − 0,15 × 1 / 2 = 0,925; S = 3 → 1 − 0,15 × 2 / 2 = 0,85.
  @Test
  void placeMultiplierIsOneMinusShareOfPlacesAmongFinishers() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600), finished("p2", 2, 660),
        finished("p3", 3, 720)));

    List<RatingEntry> result = calculator.calculate(group, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT);

    assertEquals(0, BigDecimal.ONE.compareTo(find(result, "p1").calculationDetails().placeMultiplier()));
    assertEquals(0, new BigDecimal("0.925").compareTo(find(result, "p2").calculationDetails().placeMultiplier()));
    assertEquals(0, new BigDecimal("0.85").compareTo(find(result, "p3").calculationDetails().placeMultiplier()));
  }

  // Три участника с ТР 90, 60, 30: Rсор = (90 + 60) / 2 = 75,00 (3 участника → 2 лучших по ТР по таблице Rсор, среднее 75).
  @Test
  void detailsExposeComparativeRankWhenItIsCalculatedFromCurrentRanks() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600), finished("p2", 2, 660),
        finished("p3", 3, 720)));
    RatingSheet sheet = new RatingSheet(RatingSeries.FOREST, Gender.MALE, List.of(
        new RatingEntry("p1", "Имя", "Фамилия", 2000, "Лидер", AgeGenderGroup.M18, new BigDecimal("90")),
        new RatingEntry("p2", "Имя", "Фамилия", 2000, "Лидер", AgeGenderGroup.M18, new BigDecimal("60")),
        new RatingEntry("p3", "Имя", "Фамилия", 2000, "Лидер", AgeGenderGroup.M18, new BigDecimal("30"))));

    RankCalculationDetails details = find(calculator.calculate(group, sheet, SEPARATE_START_K, STATUS_COEFFICIENT),
        "p1").calculationDetails();

    assertEquals(0, new BigDecimal("75.00").compareTo(details.comparativeRank()));
  }

  // M21, один ТР лидера 100,5, статус 0,85 → Rсор = 100,5 × 0,85 = 85,425 (без округления до сотых).
  // Два финишёра с временем 600 с: t_сравнит = 600 (оба лучших), N = 2, S = 2, k = 0,15.
  // Лидер: 600/600 × 85,425 × 1 = 85,425 → 85,43.
  // Второй: 600/600 × 85,425 × (1 − 0,15 × 1/1) = 85,425 × 0,85 = 72,61125 → 72,61.
  // Если бы Rсор округлялся до 85,43 раньше, второй получил бы 85,43 × 0,85 = 72,6155 → 72,62.
  @Test
  void comparativeRankIsNotRoundedBeforeParticipantRankIsCalculated() {
    GroupResults group = group(AgeGenderGroup.M21, List.of(finished("p1", 1, 600), finished("p2", 2, 600)));
    RatingSheet sheet = new RatingSheet(RatingSeries.FOREST, Gender.MALE, List.of(
        new RatingEntry("p1", "Имя", "Фамилия", 2000, "Лидер", AgeGenderGroup.M21, new BigDecimal("100.5"))));

    List<RatingEntry> result = calculator.calculate(group, sheet, SEPARATE_START_K, new BigDecimal("0.85"));

    assertRank(new BigDecimal("85.43"), find(result, "p1"));
    assertRank(new BigDecimal("72.61"), find(result, "p2"));
  }

  @Test
  void groupWithoutFinishersGetsNoRanks() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(
        new ParticipantResult("dns", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DID_NOT_START, null, null)));

    List<RatingEntry> result = calculator.calculate(group, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT);

    assertEquals(List.of(), result);
  }

  @Test
  void coefficientOutOfRangeIsRejected() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600)));

    assertThrows(IllegalArgumentException.class,
        () -> calculator.calculate(group, sheet(), new BigDecimal("-0.1"), STATUS_COEFFICIENT));
    assertThrows(IllegalArgumentException.class,
        () -> calculator.calculate(group, sheet(), new BigDecimal("1.5"), STATUS_COEFFICIENT));
  }

  @Test
  void nullArgumentsAreRejected() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1, 600)));

    assertThrows(NullPointerException.class, () -> calculator.calculate(null, sheet(), SEPARATE_START_K, STATUS_COEFFICIENT));
    assertThrows(NullPointerException.class, () -> calculator.calculate(group, null, SEPARATE_START_K, STATUS_COEFFICIENT));
    assertThrows(NullPointerException.class, () -> calculator.calculate(group, sheet(), null, STATUS_COEFFICIENT));
  }

  private static void assertRank(BigDecimal expected, RatingEntry entry) {
    assertEquals(0, expected.compareTo(entry.currentRank()),
        () -> "Ожидался Ri = " + expected + ", получен " + entry.currentRank());
  }

  private static RatingEntry find(List<RatingEntry> entries, String participantId) {
    return entries.stream()
        .filter(entry -> entry.participantId().equals(participantId))
        .findFirst()
        .orElseThrow();
  }

  private static GroupResults group(AgeGenderGroup ageGroup, List<ParticipantResult> participants) {
    return new GroupResults(ageGroup, participants);
  }

  private static RatingSheet sheet() {
    return new RatingSheet(RatingSeries.FOREST, Gender.MALE, List.of());
  }

  private static RatingSheet sheetWithRaw(String participantId, AgeGenderGroup group, String currentRank,
      String rawRank) {
    return new RatingSheet(RatingSeries.FOREST, Gender.MALE, List.of(
        new RatingEntry(participantId, "Имя", "Фамилия", 2000, "Лидер", group, new BigDecimal(currentRank), null,
            List.of(), rawRank == null ? null : new BigDecimal(rawRank), null)));
  }

  private static ParticipantResult dnf(String id) {
    return new ParticipantResult(id, "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DNF, null, null);
  }

  private static ParticipantResult finished(String id, int place, int seconds) {
    return new ParticipantResult(id, "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.FINISHED, place,
        Duration.ofSeconds(seconds));
  }
}
