package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.Gender;
import ru.fsork.dto.GroupComparativeRank;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;

class CompetitionRankCalculatorTest {

  // Коэффициент статуса для расчётов, где уровень не важен: 1,00 (клубный кубок Карелии / СЗФО), Rсор = средний ТР лучших.
  private static final BigDecimal STATUS_COEFFICIENT = new BigDecimal("1.00");

  private final CompetitionRankCalculator calculator = new CompetitionRankCalculator();

  // Группа из 5 участников: ⌊5/3⌋ = 1 лучший ТР (50), Rсор = 50 × 1,00 = 50,00. Ранг возрастной группы M10 = 10, расчёт выше.
  @Test
  void groupOfFiveUsesOneBestCurrentRankAndAppliesStatusCoefficient() {
    GroupResults group = group(AgeGroup.M10, finishedList(5));
    RatingSheet sheet = sheet(ranks(50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(AgeGroup.M10, result.group());
    assertEquals(new BigDecimal("50.00"), result.comparativeRank());
  }

  // Слабая группа M18: ⌊6/3⌋ = 2 лучших ТР (10, 10), среднее 10. Минимум из таблицы (65) больше среднего, берётся 65.
  // Коэффициент СЗФО 1,00: Rсор = 65 × 1,00 = 65,00.
  @Test
  void computedRankBelowAgeGroupTableIsRaisedToTableValue() {
    GroupResults group = group(AgeGroup.M18, finishedList(6));
    RatingSheet sheet = sheet(ranks(10, 10, 10, 10, 10, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("65.00"), result.comparativeRank());
  }

  // Та же слабая группа M18 с коэффициентом уровня 0,85 (Карелия): минимум 65 поднимает только средний ТР до 65,
  // затем коэффициент применяется: Rсор = 65 × 0,85 = 55,25. Без минимума было бы 10 × 0,85 = 8,50.
  @Test
  void statusCoefficientIsAppliedToAgeGroupTableMinimum() {
    GroupResults group = group(AgeGroup.M18, finishedList(6));
    RatingSheet sheet = sheet(ranks(10, 10, 10, 10, 10, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, new BigDecimal("0.85"));

    assertEquals(new BigDecimal("55.25"), result.comparativeRank());
  }

  // Сильная группа M18: ⌊6/3⌋ = 2 лучших ТР (100, 100), среднее 100; расчёт 100 × 1,00 = 100,00 выше ранга M18 из таблицы (65),
  // поэтому остаётся расчётное значение.
  @Test
  void computedRankAboveAgeGroupTableIsKept() {
    GroupResults group = group(AgeGroup.M18, finishedList(6));
    RatingSheet sheet = sheet(ranks(100, 100, 10, 10, 10, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("100.00"), result.comparativeRank());
  }

  // Группа из 9 участников: ⌊9/3⌋ = 3 лучших ТР (90, 80, 70), среднее 80; Rсор = 80 × 1,00 = 80,00.
  @Test
  void groupOfNineUsesThreeBestCurrentRanks() {
    GroupResults group = group(AgeGroup.M18, finishedList(9));
    RatingSheet sheet = sheet(ranks(90, 80, 70, 60, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("80.00"), result.comparativeRank());
  }

  // Группа из 30 участников: 0,34 × 30 = 10,2 → ⌊10,2⌋ = 10 лучших по доле, но не более 5 участников.
  // В топ-5 входят ТР 100 (пять раз), среднее 100; Rсор = 100 × 1,00 = 100,00.
  // Без ограничения в топ-10 вошли бы пять ТР 10: (5 × 100 + 5 × 10) / 10 = 55, ниже минимума таблицы M18 (65) → 65,00.
  // Значение 100,00 доказывает, что в расчёт попали только пять лучших.
  @Test
  void largeGroupUsesAtMostFiveBestCurrentRanks() {
    GroupResults group = group(AgeGroup.M18, finishedList(30));
    RatingSheet sheet = sheet(ranks(100, 100, 100, 100, 100,
        10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("100.00"), result.comparativeRank());
  }

  // Группа из 8 участников: ⌊8/3⌋ = 2 лучших ТР (80, 70), среднее 75; Rсор = 75 × 1,00 = 75,00.
  @Test
  void groupOfEightUsesTwoBestCurrentRanks() {
    GroupResults group = group(AgeGroup.M18, finishedList(8));
    RatingSheet sheet = sheet(ranks(80, 70, 60, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("75.00"), result.comparativeRank());
  }

  // Группа из 6 участников: ⌊6/3⌋ = 2 лучших ТР (60, 50), среднее 55; Rсор = 55 × 1,00 = 55,00. Ранг M10 = 10, расчёт выше.
  @Test
  void groupOfSixUsesTwoBestCurrentRanks() {
    GroupResults group = group(AgeGroup.M10, finishedList(6));
    RatingSheet sheet = sheet(ranks(60, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("55.00"), result.comparativeRank());
  }

  // Снятый участник (ТР 100) учитывается в N = 6 и входит в топ-2: среднее (100+50)/2 = 75; Rсор = 75 × 1,00 = 75,00.
  @Test
  void disqualifiedParticipantCountsAndCanBeInTop() {
    List<ParticipantResult> participants = new ArrayList<>(finishedList(6));
    participants.set(0, new ParticipantResult("p1", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DNF, null, null));
    GroupResults group = group(AgeGroup.M18, participants);
    RatingSheet sheet = sheet(ranks(100, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("75.00"), result.comparativeRank());
  }

  // Не стартовавший (ТР 1000) не учитывается: N = 6, топ-2 из ТР 60..10 - среднее (60+50)/2 = 55; Rсор = 55 × 1,00 = 55,00.
  // Ранг M10 = 10, расчёт выше.
  @Test
  void didNotStartParticipantIsExcludedFromCountAndRanking() {
    List<ParticipantResult> participants = new ArrayList<>(finishedList(6));
    participants.add(new ParticipantResult("dns", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DID_NOT_START, null, null));
    GroupResults group = group(AgeGroup.M10, participants);
    List<RatingEntry> entries = new ArrayList<>(ranks(60, 50, 40, 30, 20, 10));
    entries.add(rating("dns", "1000"));

    GroupComparativeRank result = calculator.calculate(group, new RatingSheet(RatingSeries.FOREST, Gender.MALE, entries), STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("55.00"), result.comparativeRank());
  }

  // Группа из одного участника: Rсор = его ТР 42 × 1,00 = 42,00. Ранг M10 = 10, расчёт выше.
  @Test
  void singleParticipantGroupUsesOwnCurrentRank() {
    GroupResults group = group(AgeGroup.M10, List.of(finished("p1", 1)));
    RatingSheet sheet = sheet(rating("p1", "42"));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("42.00"), result.comparativeRank());
  }

  // Коэффициент уровня умножает средний ТР, а не добавляется к единице: одиночный участник с ТР 100.
  // Первенство спортивной школы 0,70 → Rсор = 70,00; Петрозаводск/Карелия/Онежская весна 0,85 → 85,00; СЗФО 1,00 → 100,00.
  // Если бы использовалось (1 + коэффициент), получилось бы 101,00 вместо 100,00 при коэффициенте 1,00.
  @Test
  void statusCoefficientMultipliesAverageRankOfTopParticipants() {
    GroupResults group = group(AgeGroup.M18, List.of(finished("p1", 1)));
    RatingSheet sheet = sheet(rating("p1", "100"));

    assertEquals(new BigDecimal("70.00"),
        calculator.calculate(group, sheet, new BigDecimal("0.70")).comparativeRank());
    assertEquals(new BigDecimal("85.00"),
        calculator.calculate(group, sheet, new BigDecimal("0.85")).comparativeRank());
    assertEquals(new BigDecimal("100.00"),
        calculator.calculate(group, sheet, new BigDecimal("1.00")).comparativeRank());
  }

  // Группа из 3 участников M21: ⌊3/3⌋ = 1 лучший ТР (100,5); Rсор = 100,5 × 0,85 = 85,425, округление HALF_UP до двух знаков: 85,43.
  // Ранг M21 из таблицы = 85, расчёт выше, поэтому округлённое значение остаётся.
  @Test
  void resultIsRoundedToTwoDecimalPlaces() {
    GroupResults group = group(AgeGroup.M21, finishedList(3));
    RatingSheet sheet = sheet(rating("p1", "100.5"), rating("p2", "10"), rating("p3", "10"));

    GroupComparativeRank result = calculator.calculate(group, sheet, new BigDecimal("0.85"));

    assertEquals(new BigDecimal("85.43"), result.comparativeRank());
  }

  // Нет ни одного ТР в листе ранга: Rсор берётся из таблицы для 12 лет - 30, коэффициент 1,00 → 30,00.
  @Test
  void fallsBackToAgeGroupTableWhenNoCurrentRanksAvailable() {
    GroupResults group = group(AgeGroup.M12, finishedList(3));

    GroupComparativeRank result = calculator.calculate(group, sheet(), STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("30.00"), result.comparativeRank());
  }

  // Нет ТР, коэффициент уровня 0,70 применяется и к значению из таблицы: 21 год - 85 × 0,70 = 59,50.
  @Test
  void statusCoefficientIsAppliedToAgeGroupTableFallback() {
    GroupResults group = group(AgeGroup.M21, finishedList(3));

    GroupComparativeRank result = calculator.calculate(group, sheet(), new BigDecimal("0.70"));

    assertEquals(new BigDecimal("59.50"), result.comparativeRank());
  }

  // Все участники группы не стартовали: Rсор берётся из таблицы для 21 года - 85, коэффициент 1,00 → 85,00.
  @Test
  void fallsBackToAgeGroupTableWhenGroupHasNoStartedParticipants() {
    GroupResults group = group(AgeGroup.M21, List.of(
        new ParticipantResult("dns", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DID_NOT_START, null, null)));
    RatingSheet sheet = sheet(rating("dns", "70"));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("85.00"), result.comparativeRank());
  }

  // Пустой список участников группы: Rсор берётся из таблицы для 21 года - 85, коэффициент 1,00 → 85,00.
  @Test
  void fallsBackToAgeGroupTableWhenGroupIsEmpty() {
    GroupResults group = group(AgeGroup.M21, List.of());

    GroupComparativeRank result = calculator.calculate(group, sheet(), STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("85.00"), result.comparativeRank());
  }

  // Ж21А: ТР участников есть (10, 10, 11), но по группе Rсор нельзя рассчитать, поэтому берётся из таблицы - 70, коэффициент 1,00 → 70,00.
  // Расчёт по ТР дал бы 10,64, это значение не используется.
  @Test
  void womenTwentyOneAGroupAlwaysTakesRankFromTable() {
    GroupResults group = group(AgeGroup.W21A, finishedList(3));
    RatingSheet sheet = sheet(ranks(10, 10, 11));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("70.00"), result.comparativeRank());
  }

  // М21А: как и Ж21А, особая группа — Rсор не считается, ранг берётся из таблицы (ключ «21A» → 70), коэффициент 1,00 → 70,00.
  // ТР участников (10, 10, 11) есть, но не используются.
  @Test
  void menTwentyOneAGroupAlwaysTakesRankFromTable() {
    GroupResults group = group(AgeGroup.M21A, finishedList(3));
    RatingSheet sheet = sheet(ranks(10, 10, 11));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("70.00"), result.comparativeRank());
  }

  // Значения таблицы «Ранг возрастной группы» из README: 10 лет - 10, 14 лет - 40, 55 лет - 50, 20 лет - 70, 35 лет - 70.
  @Test
  void ageGroupTableMatchesRules() {
    assertEquals(new BigDecimal("10.00"), fallback(AgeGroup.M10).comparativeRank());
    assertEquals(new BigDecimal("40.00"), fallback(AgeGroup.W14).comparativeRank());
    assertEquals(new BigDecimal("50.00"), fallback(AgeGroup.M55).comparativeRank());
    assertEquals(new BigDecimal("70.00"), fallback(AgeGroup.W20).comparativeRank());
    assertEquals(new BigDecimal("70.00"), fallback(AgeGroup.M35).comparativeRank());
  }

  // Каждая возрастная группа из AgeGroup имеет ранг в таблице «Ранг возрастной группы» (README, 4.1),
  // иначе расчёт Rсор для группы без ТР упадёт. Проверяем, что для всех групп получается непустое значение.
  @Test
  void everyAgeGroupHasRankInTable() {
    for (AgeGroup ageGroup : AgeGroup.values()) {
      assertNotNull(fallback(ageGroup).comparativeRank(), ageGroup.name());
    }
  }

  // Null вместо результатов группы отклоняется с NullPointerException.
  @Test
  void nullGroupIsRejected() {
    RatingSheet sheet = sheet();

    assertThrows(NullPointerException.class, () -> calculator.calculate(null, sheet, STATUS_COEFFICIENT));
  }

  private GroupComparativeRank fallback(AgeGroup ageGroup) {
    GroupResults group = group(ageGroup, finishedList(1));
    return calculator.calculate(group, sheet(), STATUS_COEFFICIENT);
  }

  private static GroupResults group(AgeGroup ageGroup, List<ParticipantResult> participants) {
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

  private static ParticipantResult finished(String id, int place) {
    return new ParticipantResult(id, "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.FINISHED, place,
        Duration.ofSeconds(600 + place));
  }

  private static RatingEntry rating(String id, String currentRank) {
    return new RatingEntry(id, "Имя", "Фамилия", 2000, "Лидер", AgeGroup.M18, new BigDecimal(currentRank));
  }
}
