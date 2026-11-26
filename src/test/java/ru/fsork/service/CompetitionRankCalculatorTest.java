package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.Gender;
import ru.fsork.dto.GroupComparativeRank;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.SportRank;

class CompetitionRankCalculatorTest {

  // Коэффициент статуса для расчётов, где уровень не важен: 1,00 (клубный кубок Карелии / СЗФО), Rсор = базовый ранг.
  private static final BigDecimal STATUS_COEFFICIENT = new BigDecimal("1.00");

  private final CompetitionRankCalculator calculator = new CompetitionRankCalculator();

  // Группа из 5 участников: ⌊5/3⌋ = 1 лучший ТР (50), Rсор = 50 × 1,00 = 50,00. Ранг возрастной группы M10 = 10, расчёт выше.
  @Test
  void groupOfFiveUsesOneBestCurrentRankAndAppliesStatusCoefficient() {
    GroupResults group = group(AgeGenderGroup.M10, finishedList(5));
    RatingSheet sheet = sheet(ranks(50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(AgeGenderGroup.M10, result.group());
    assertEquals(new BigDecimal("50.00"), result.comparativeRank());
  }

  // Слабая группа M18 без разрядов: ⌊6/3⌋ = 2 лучших ТР (10, 10), среднее 10. Средний балл разрядов 0 < порога 52,
  // поэтому остаётся расчётное среднее: Rсор = 10 × 1,00 = 10,00 (ранг по умолчанию 65 не применяется).
  @Test
  void belowDefaultWithoutSportTitlesKeepsCalculatedAverage() {
    GroupResults group = group(AgeGenderGroup.M18, finishedList(6));
    RatingSheet sheet = sheet(ranks(10, 10, 10, 10, 10, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("10.00"), result.comparativeRank());
  }

  // М18, N = 9 → ⌊9 × 0,34⌋ = 3 лучших по ТР, среднее 10 < 65. Средний балл разрядов: 5 ЗМС (5 × 100 = 500) / 9 = 55,56 ≥ 52
  // → берётся ранг по умолчанию 65. Коэффициент уровня 0,85: Rсор = 65 × 0,85 = 55,25.
  @Test
  void statusCoefficientIsAppliedToDefaultRank() {
    GroupResults group = group(AgeGenderGroup.M18, finishedWithRanks(9, SportRank.ZMS, SportRank.ZMS, SportRank.ZMS,
        SportRank.ZMS, SportRank.ZMS));
    RatingSheet sheet = sheet(ranks(10, 10, 10, 10, 10, 10, 10, 10, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, new BigDecimal("0.85"));

    assertEquals(new BigDecimal("55.25"), result.comparativeRank());
  }

  // Сильная группа M18: ⌊6/3⌋ = 2 лучших ТР (100, 100), среднее 100 ≥ 65 → остаётся расчётное значение 100,00.
  @Test
  void computedRankAboveDefaultIsKept() {
    GroupResults group = group(AgeGenderGroup.M18, finishedList(6));
    RatingSheet sheet = sheet(ranks(100, 100, 10, 10, 10, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("100.00"), result.comparativeRank());
  }

  // Группа из 9 участников: ⌊9/3⌋ = 3 лучших ТР (90, 80, 70), среднее 80; Rсор = 80 × 1,00 = 80,00.
  @Test
  void groupOfNineUsesThreeBestCurrentRanks() {
    GroupResults group = group(AgeGenderGroup.M18, finishedList(9));
    RatingSheet sheet = sheet(ranks(90, 80, 70, 60, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("80.00"), result.comparativeRank());
  }

  // Группа из 30 участников: 0,34 × 30 = 10,2 → ⌊10,2⌋ = 10 лучших по доле, но не более 5 участников.
  // В топ-5 входят пять ТР 100, среднее 100 ≥ 65 → Rсор = 100,00.
  // Если бы в расчёт попали десять лучших, среднее было бы (5 × 100 + 5 × 10) / 10 = 55 < 65, и результат был бы 65,00.
  @Test
  void largeGroupUsesAtMostFiveBestCurrentRanks() {
    GroupResults group = group(AgeGenderGroup.M18, finishedList(30));
    RatingSheet sheet = sheet(ranks(100, 100, 100, 100, 100,
        10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("100.00"), result.comparativeRank());
  }

  // Группа из 8 участников: ⌊8/3⌋ = 2 лучших ТР (80, 70), среднее 75; Rсор = 75 × 1,00 = 75,00.
  @Test
  void groupOfEightUsesTwoBestCurrentRanks() {
    GroupResults group = group(AgeGenderGroup.M18, finishedList(8));
    RatingSheet sheet = sheet(ranks(80, 70, 60, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("75.00"), result.comparativeRank());
  }

  // Группа из 6 участников: ⌊6/3⌋ = 2 лучших ТР (60, 50), среднее 55; Rсор = 55 × 1,00 = 55,00. Ранг M10 = 10, расчёт выше.
  @Test
  void groupOfSixUsesTwoBestCurrentRanks() {
    GroupResults group = group(AgeGenderGroup.M10, finishedList(6));
    RatingSheet sheet = sheet(ranks(60, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("55.00"), result.comparativeRank());
  }

  // Снятый участник (ТР 100) учитывается в N = 6 и входит в топ-2: среднее (100+50)/2 = 75; Rсор = 75 × 1,00 = 75,00.
  @Test
  void disqualifiedParticipantCountsAndCanBeInTop() {
    List<ParticipantResult> participants = new ArrayList<>(finishedList(6));
    participants.set(0, new ParticipantResult("p1", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DNF, null, null));
    GroupResults group = group(AgeGenderGroup.M18, participants);
    RatingSheet sheet = sheet(ranks(100, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("75.00"), result.comparativeRank());
  }

  // Не стартовавший (ТР 1000, ЗМС) не учитывается: N = 6, топ-2 из ТР 60..10, среднее (60+50)/2 = 55; Rсор = 55 × 1,00 = 55,00.
  // Если бы он учитывался, N = 7, топ-2, среднее (1000+60)/2 = 530 — итог был бы не 55,00.
  @Test
  void didNotStartParticipantIsExcludedFromCountAndRanking() {
    List<ParticipantResult> participants = new ArrayList<>(finishedList(6));
    participants.add(new ParticipantResult("dns", "Имя", "Фамилия", 2000, "Лидер", SportRank.ZMS,
        ParticipantStatus.DID_NOT_START, null, null));
    GroupResults group = group(AgeGenderGroup.M10, participants);
    List<RatingEntry> entries = new ArrayList<>(ranks(60, 50, 40, 30, 20, 10));
    entries.add(rating("dns", "1000"));

    GroupComparativeRank result = calculator.calculate(group, new RatingSheet(RatingSeries.FOREST, Gender.MALE, entries),
        STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("55.00"), result.comparativeRank());
  }

  // Не стартовавший ЗМС не учитывается в среднем разряде. M35, финишировавших 8: МС, МС, КМС, 1 = 80 + 80 + 65 + 50 = 275.
  // Средний балл 275 / 8 = 34,38 < 40 → среднее ТР 60 (ранг по умолчанию 75 не применяется).
  // Если бы DNS учитывался, N = 9: (275 + 100) / 9 = 41,67 ≥ 40 → 75,00.
  @Test
  void didNotStartParticipantSportTitleIsNotCounted() {
    List<ParticipantResult> participants = new ArrayList<>(finishedWithRanks(8, SportRank.MS, SportRank.MS,
        SportRank.KMS, SportRank.FIRST));
    participants.add(new ParticipantResult("dns", "Имя", "Фамилия", 2000, "Лидер", SportRank.ZMS,
        ParticipantStatus.DID_NOT_START, null, null));
    GroupResults group = group(AgeGenderGroup.M35, participants);
    List<RatingEntry> entries = new ArrayList<>(ranks(60, 60, 60, 60, 60, 60, 60, 60));
    entries.add(rating("dns", "1000"));

    GroupComparativeRank result = calculator.calculate(group, new RatingSheet(RatingSeries.FOREST, Gender.MALE, entries),
        STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("60.00"), result.comparativeRank());
  }

  // Группа из одного участника: Rсор = его ТР 42 × 1,00 = 42,00. Ранг M10 = 10, расчёт выше.
  @Test
  void singleParticipantGroupUsesOwnCurrentRank() {
    GroupResults group = group(AgeGenderGroup.M10, List.of(finished("p1", 1)));
    RatingSheet sheet = sheet(rating("p1", "42"));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("42.00"), result.comparativeRank());
  }

  // Коэффициент уровня умножает средний ТР, а не добавляется к единице: одиночный участник с ТР 100 (≥ 65, расчёт выше).
  // Первенство спортивной школы 0,70 → Rсор = 70,00; Петрозаводск/Карелия/Онежская весна 0,85 → 85,00; СЗФО 1,00 → 100,00.
  // Если бы использовалось (1 + коэффициент), получилось бы 101,00 вместо 100,00 при коэффициенте 1,00.
  @Test
  void statusCoefficientMultipliesAverageRankOfTopParticipants() {
    GroupResults group = group(AgeGenderGroup.M18, List.of(finished("p1", 1)));
    RatingSheet sheet = sheet(rating("p1", "100"));

    assertEquals(new BigDecimal("70.00"),
        calculator.calculate(group, sheet, new BigDecimal("0.70")).comparativeRank());
    assertEquals(new BigDecimal("85.00"),
        calculator.calculate(group, sheet, new BigDecimal("0.85")).comparativeRank());
    assertEquals(new BigDecimal("100.00"),
        calculator.calculate(group, sheet, new BigDecimal("1.00")).comparativeRank());
  }

  // Группа из 3 участников M21: ⌊3/3⌋ = 1 лучший ТР (100,5) ≥ 85 → расчётное значение; Rсор = 100,5 × 0,85 = 85,425.
  // Rсор не округляется: округление выполняется только для итогового Ri и для вывода в Excel.
  @Test
  void comparativeRankIsNotRoundedInternally() {
    GroupResults group = group(AgeGenderGroup.M21, finishedList(3));
    RatingSheet sheet = sheet(rating("p1", "100.5"), rating("p2", "10"), rating("p3", "10"));

    GroupComparativeRank result = calculator.calculate(group, sheet, new BigDecimal("0.85"));

    assertEquals(0, new BigDecimal("85.425").compareTo(result.comparativeRank()));
  }

  // Кейс 1 (сильные гости без ранга): М21, N = 15 → топ-5 по доле, все ТР 60 < 85. Разряды всех 15: 10 × МС + 5 × КМС =
  // 800 + 325 = 1125; средний балл 1125 / 15 = 75,00 ≥ 65 → ранг по умолчанию 85,00.
  @Test
  void strongGuestsInYoungGroupRaiseRankToDefault() {
    GroupResults group = group(AgeGenderGroup.M21, finishedWithRanks(15,
        SportRank.MS, SportRank.MS, SportRank.MS, SportRank.MS, SportRank.MS,
        SportRank.MS, SportRank.MS, SportRank.MS, SportRank.MS, SportRank.MS,
        SportRank.KMS, SportRank.KMS, SportRank.KMS, SportRank.KMS, SportRank.KMS));
    RatingSheet sheet = sheet(ranks(60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("85.00"), result.comparativeRank());
  }

  // Кейс 1, другой пример: М21, N = 12 → топ-4 по доле, все ТР 60 < 85. Разряды: 6 × МС, 6 × КМС = 480 + 390 = 870;
  // средний балл 870 / 12 = 72,50 ≥ 65 → ранг по умолчанию 85,00.
  @Test
  void strongGuestsInSmallYoungGroupRaiseRankToDefault() {
    GroupResults group = group(AgeGenderGroup.M21, finishedWithRanks(12,
        SportRank.MS, SportRank.MS, SportRank.MS, SportRank.MS, SportRank.MS, SportRank.MS,
        SportRank.KMS, SportRank.KMS, SportRank.KMS, SportRank.KMS, SportRank.KMS, SportRank.KMS));
    RatingSheet sheet = sheet(ranks(60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("85.00"), result.comparativeRank());
  }

  // Кейс 2 для М21 (слабая группа ЧиП РК): N = 12 → топ-4, все ТР 60 < 85. Разряды: МС, МС, КМС, КМС, КМС, 1, 1, 1 и
  // 4 без разряда = 160 + 195 + 150 = 505; средний балл 505 / 12 = 42,08 < 65 → расчётное среднее 60,00 (а не 85).
  @Test
  void weakYoungGroupWithKmsTitlesKeepsCalculatedAverage() {
    GroupResults group = group(AgeGenderGroup.M21, finishedWithRanks(12,
        SportRank.MS, SportRank.MS, SportRank.KMS, SportRank.KMS, SportRank.KMS,
        SportRank.FIRST, SportRank.FIRST, SportRank.FIRST));
    RatingSheet sheet = sheet(ranks(60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("60.00"), result.comparativeRank());
  }

  // Кейс 2 (слабая группа): М35, N = 12 → топ-4, все ТР 60 < 75. Разряды: КМС, 2, 2, 3 и 8 без разряда =
  // 65 + 35 + 35 + 25 = 160; средний балл 160 / 12 = 13,33 < 40 → расчётное среднее 60,00 (а не ранг по умолчанию 75).
  @Test
  void weakMasterGroupKeepsCalculatedAverage() {
    GroupResults group = group(AgeGenderGroup.M35, finishedWithRanks(12,
        SportRank.KMS, SportRank.SECOND, SportRank.SECOND, SportRank.THIRD));
    RatingSheet sheet = sheet(ranks(60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("60.00"), result.comparativeRank());
  }

  // Кейс 2 для М35 (слабая группа ЧиП РК): МС, КМС, КМС, 1, N = 12 → топ-4, все ТР 60 < 75.
  // Сумма 80 + 65 + 65 + 50 = 260; средний балл 260 / 12 = 21,67 < 40 → расчётное среднее 60,00.
  @Test
  void weakMasterGroupWithSportTitlesFromUserExampleKeepsCalculatedAverage() {
    GroupResults group = group(AgeGenderGroup.M35, finishedWithRanks(12,
        SportRank.MS, SportRank.KMS, SportRank.KMS, SportRank.FIRST));
    RatingSheet sheet = sheet(ranks(60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60, 60));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("60.00"), result.comparativeRank());
  }

  // Кейс 1 для М35 (сильные гости, ККК): N = 4 → топ-1 по доле, ТР 60 < 75. Разряды: МС, МС, КМС, 1 = 275;
  // средний балл 275 / 4 = 68,75 ≥ 40 → ранг по умолчанию 75,00.
  @Test
  void strongGuestsInMasterGroupRaiseRankToDefault() {
    GroupResults group = group(AgeGenderGroup.M35, finishedWithRanks(4,
        SportRank.MS, SportRank.MS, SportRank.KMS, SportRank.FIRST));
    RatingSheet sheet = sheet(ranks(60, 60, 60, 60));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("75.00"), result.comparativeRank());
  }

  // Разряд из листа ранга используется, если в протоколе разряда нет. М21, N = 15: в протоколе разрядов нет,
  // в листе ранга 10 × МС и 5 × КМС → средний балл 1125 / 15 = 75,00 ≥ 65 → 85,00.
  @Test
  void sportRankFromRatingSheetIsUsedWhenProtocolHasNone() {
    GroupResults group = group(AgeGenderGroup.M21, finishedList(15));
    List<RatingEntry> entries = new ArrayList<>();
    for (int i = 1; i <= 15; i++) {
      SportRank sportRank = i <= 10 ? SportRank.MS : SportRank.KMS;
      entries.add(ratingWithSportRank("p" + i, "60", sportRank));
    }

    GroupComparativeRank result = calculator.calculate(group, new RatingSheet(RatingSeries.FOREST, Gender.MALE, entries),
        STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("85.00"), result.comparativeRank());
  }

  // Нет ни одного ТР в листе ранга: Rсор берётся из таблицы для 12 лет - 25, коэффициент 1,00 → 25,00.
  @Test
  void fallsBackToAgeGroupTableWhenNoCurrentRanksAvailable() {
    GroupResults group = group(AgeGenderGroup.M12, finishedList(3));

    GroupComparativeRank result = calculator.calculate(group, sheet(), STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("25.00"), result.comparativeRank());
  }

  // Нет ТР, коэффициент уровня 0,70 применяется и к значению из таблицы: 21 год - 85 × 0,70 = 59,50.
  @Test
  void statusCoefficientIsAppliedToAgeGroupTableFallback() {
    GroupResults group = group(AgeGenderGroup.M21, finishedList(3));

    GroupComparativeRank result = calculator.calculate(group, sheet(), new BigDecimal("0.70"));

    assertEquals(new BigDecimal("59.50"), result.comparativeRank());
  }

  // Все участники группы не стартовали: Rсор берётся из таблицы для 21 года - 85, коэффициент 1,00 → 85,00.
  @Test
  void fallsBackToAgeGroupTableWhenGroupHasNoStartedParticipants() {
    GroupResults group = group(AgeGenderGroup.M21, List.of(
        new ParticipantResult("dns", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DID_NOT_START, null, null)));
    RatingSheet sheet = sheet(rating("dns", "70"));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("85.00"), result.comparativeRank());
  }

  // Пустой список участников группы: Rсор берётся из таблицы для 21 года - 85, коэффициент 1,00 → 85,00.
  @Test
  void fallsBackToAgeGroupTableWhenGroupIsEmpty() {
    GroupResults group = group(AgeGenderGroup.M21, List.of());

    GroupComparativeRank result = calculator.calculate(group, sheet(), STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("85.00"), result.comparativeRank());
  }

  // Ж21А: ТР участников есть (10, 10, 11), но особая группа — Rсор не считается, ранг берётся из таблицы (21A → 75),
  // коэффициент 1,00 → 75,00. Расчёт по ТР дал бы 10,67, это значение не используется.
  @Test
  void womenTwentyOneAGroupAlwaysTakesRankFromTable() {
    GroupResults group = group(AgeGenderGroup.W21A, finishedList(3));
    RatingSheet sheet = sheet(ranks(10, 10, 11));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("75.00"), result.comparativeRank());
  }

  // М21А: как и Ж21А, особая группа — Rсор не считается, ранг берётся из таблицы (21A → 75), коэффициент 1,00 → 75,00.
  // ТР участников (10, 10, 11) есть, но не используются.
  @Test
  void menTwentyOneAGroupAlwaysTakesRankFromTable() {
    GroupResults group = group(AgeGenderGroup.M21A, finishedList(3));
    RatingSheet sheet = sheet(ranks(10, 10, 11));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("75.00"), result.comparativeRank());
  }

  // Значения таблицы «Ранг возрастной группы» (application.yml / README 4.1): 10 лет - 10, 14 лет - 40, 55 лет - 55,
  // 20 лет - 75, 35 лет - 75.
  @Test
  void ageGroupTableMatchesRules() {
    assertEquals(new BigDecimal("10.00"), fallback(AgeGenderGroup.M10).comparativeRank());
    assertEquals(new BigDecimal("40.00"), fallback(AgeGenderGroup.W14).comparativeRank());
    assertEquals(new BigDecimal("55.00"), fallback(AgeGenderGroup.M55).comparativeRank());
    assertEquals(new BigDecimal("75.00"), fallback(AgeGenderGroup.W20).comparativeRank());
    assertEquals(new BigDecimal("75.00"), fallback(AgeGenderGroup.M35).comparativeRank());
  }

  // Каждая возрастная группа из AgeGenderGroup имеет ранг в таблице возрастных групп, иначе расчёт Rсор для группы
  // без ТР упадёт. Проверяем, что для всех групп получается непустое значение.
  @Test
  void everyAgeGroupHasRankInTable() {
    for (AgeGenderGroup ageGroup : AgeGenderGroup.values()) {
      assertNotNull(fallback(ageGroup).comparativeRank(), ageGroup.name());
    }
  }

  // Null вместо результатов группы отклоняется с NullPointerException.
  @Test
  void nullGroupIsRejected() {
    RatingSheet sheet = sheet();

    assertThrows(NullPointerException.class, () -> calculator.calculate(null, sheet, STATUS_COEFFICIENT));
  }

  private GroupComparativeRank fallback(AgeGenderGroup ageGroup) {
    GroupResults group = group(ageGroup, finishedList(1));
    return calculator.calculate(group, sheet(), STATUS_COEFFICIENT);
  }

  private static GroupResults group(AgeGenderGroup ageGroup, List<ParticipantResult> participants) {
    return new GroupResults(ageGroup, participants);
  }

  private static RatingSheet sheet(RatingEntry... entries) {
    return new RatingSheet(RatingSeries.FOREST, Gender.MALE, List.of(entries));
  }

  private static RatingSheet sheet(List<RatingEntry> entries) {
    return new RatingSheet(RatingSeries.FOREST, Gender.MALE, entries);
  }

  private static List<RatingEntry> ranks(int... ranks) {
    List<RatingEntry> entries = new ArrayList<>();
    for (int i = 0; i < ranks.length; i++) {
      entries.add(rating("p" + (i + 1), String.valueOf(ranks[i])));
    }
    return entries;
  }

  private static List<ParticipantResult> finishedList(int count) {
    List<ParticipantResult> participants = new ArrayList<>();
    for (int i = 1; i <= count; i++) {
      participants.add(finished("p" + i, i));
    }
    return participants;
  }

  // Финишировавшие участники p1..pN, первым назначаются переданные разряды (остальные без разряда).
  private static List<ParticipantResult> finishedWithRanks(int count, SportRank... sportRanks) {
    List<ParticipantResult> participants = new ArrayList<>();
    for (int i = 1; i <= count; i++) {
      SportRank sportRank = i <= sportRanks.length ? sportRanks[i - 1] : null;
      participants.add(new ParticipantResult("p" + i, "Имя", "Фамилия", 2000, "Лидер", sportRank,
          ParticipantStatus.FINISHED, i, Duration.ofSeconds(600 + i)));
    }
    return participants;
  }

  private static ParticipantResult finished(String id, int place) {
    return new ParticipantResult(id, "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.FINISHED, place,
        Duration.ofSeconds(600 + place));
  }

  private static RatingEntry rating(String id, String currentRank) {
    return ratingWithSportRank(id, currentRank, null);
  }

  private static RatingEntry ratingWithSportRank(String id, String currentRank, SportRank sportRank) {
    return new RatingEntry(id, "Имя", "Фамилия", 2000, "Лидер", sportRank, AgeGenderGroup.M18,
        new BigDecimal(currentRank), null, List.of(), null, null);
  }
}
