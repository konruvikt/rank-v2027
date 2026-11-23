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
import ru.fsork.dto.GroupComparativeRank;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;

class CompetitionRankCalculatorTest {

  // Коэффициент статуса уровня KARELIA_CHAMPIONSHIP (README 4.2): 0,03.
  private static final BigDecimal STATUS_COEFFICIENT = new BigDecimal("0.03");

  private final CompetitionRankCalculator calculator = new CompetitionRankCalculator();

  // Группа из 5 участников: берутся все ТР (50, 40, 30, 20, 10), среднее 30; Rсор = 30 × 1,03 = 30,90.
  @Test
  void groupOfFiveUsesAllParticipantsAndAppliesStatusCoefficient() {
    GroupResults group = group(AgeGroup.M16, finishedList(5));
    RatingSheet sheet = sheet(ranks(50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(AgeGroup.M16, result.group());
    assertEquals(new BigDecimal("30.90"), result.comparativeRank());
  }

  // Группа из 9 участников: берутся 7 лучших ТР (90..30), среднее 60; Rсор = 60 × 1,03 = 61,80.
  @Test
  void groupOfNineUsesSevenBestCurrentRanks() {
    GroupResults group = group(AgeGroup.M18, finishedList(9));
    RatingSheet sheet = sheet(ranks(90, 80, 70, 60, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("61.80"), result.comparativeRank());
  }

  // Группа из 8 участников: берутся 6 лучших ТР (80..30), среднее 55; Rсор = 55 × 1,03 = 56,65.
  @Test
  void groupOfSevenOrEightUsesSixBestCurrentRanks() {
    GroupResults group = group(AgeGroup.M18, finishedList(8));
    RatingSheet sheet = sheet(ranks(80, 70, 60, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("56.65"), result.comparativeRank());
  }

  // Группа из 6 участников: берутся 5 лучших ТР (60..20), среднее 40; Rсор = 40 × 1,03 = 41,20.
  @Test
  void groupOfSixUsesFiveBestCurrentRanks() {
    GroupResults group = group(AgeGroup.M18, finishedList(6));
    RatingSheet sheet = sheet(ranks(60, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("41.20"), result.comparativeRank());
  }

  // Снятый участник (ТР 100) учитывается в N = 6 и входит в топ-5: среднее (100+50+40+30+20)/5 = 48; Rсор = 48 × 1,03 = 49,44.
  @Test
  void disqualifiedParticipantCountsAndCanBeInTop() {
    List<ParticipantResult> participants = new ArrayList<>(finishedList(6));
    participants.set(0, new ParticipantResult("p1", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DNF, null, null));
    GroupResults group = group(AgeGroup.M18, participants);
    RatingSheet sheet = sheet(ranks(100, 50, 40, 30, 20, 10));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("49.44"), result.comparativeRank());
  }

  // Не стартовавший (ТР 1000) не учитывается: N = 6, топ-5 из ТР 60..10 - среднее 40; Rсор = 40 × 1,03 = 41,20.
  @Test
  void didNotStartParticipantIsExcludedFromCountAndRanking() {
    List<ParticipantResult> participants = new ArrayList<>(finishedList(6));
    participants.add(new ParticipantResult("dns", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DID_NOT_START, null, null));
    GroupResults group = group(AgeGroup.M18, participants);
    List<RatingEntry> entries = new ArrayList<>(ranks(60, 50, 40, 30, 20, 10));
    entries.add(rating("dns", "1000"));

    GroupComparativeRank result = calculator.calculate(group, new RatingSheet(RatingSeries.FOREST, Gender.MALE, entries), STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("41.20"), result.comparativeRank());
  }

  // Группа из одного участника: Rсор = его ТР 42 × 1,03 = 43,26.
  @Test
  void singleParticipantGroupUsesOwnCurrentRank() {
    GroupResults group = group(AgeGroup.M18, List.of(finished("p1", 1)));
    RatingSheet sheet = sheet(rating("p1", "42"));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("43.26"), result.comparativeRank());
  }

  // Среднее (10+10+11)/3 = 10,3333… × 1,03 = 10,6433…; проверяем округление до двух знаков: 10,64.
  @Test
  void resultIsRoundedToTwoDecimalPlaces() {
    GroupResults group = group(AgeGroup.M18, finishedList(3));
    RatingSheet sheet = sheet(ranks(10, 10, 11));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("10.64"), result.comparativeRank());
  }

  // Нет ни одного ТР в листе ранга: Rсор берётся из таблицы для 12 лет - 30.
  @Test
  void fallsBackToAgeGroupTableWhenNoCurrentRanksAvailable() {
    GroupResults group = group(AgeGroup.M12, finishedList(3));

    GroupComparativeRank result = calculator.calculate(group, sheet(), STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("30"), result.comparativeRank());
  }

  // Все участники группы не стартовали: Rсор берётся из таблицы для 21 года - 85.
  @Test
  void fallsBackToAgeGroupTableWhenGroupHasNoStartedParticipants() {
    GroupResults group = group(AgeGroup.M21, List.of(
        new ParticipantResult("dns", "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DID_NOT_START, null, null)));
    RatingSheet sheet = sheet(rating("dns", "70"));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("85"), result.comparativeRank());
  }

  // Пустой список участников группы: Rсор берётся из таблицы для 21 года - 85.
  @Test
  void fallsBackToAgeGroupTableWhenGroupIsEmpty() {
    GroupResults group = group(AgeGroup.M21, List.of());

    GroupComparativeRank result = calculator.calculate(group, sheet(), STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("85"), result.comparativeRank());
  }

  // Ж21А: ТР участников есть (10, 10, 11), но по группе Rсор нельзя рассчитать, поэтому берётся из таблицы - 70.
  // Расчёт по ТР дал бы 10,64, это значение не используется.
  @Test
  void womenTwentyOneAGroupAlwaysTakesRankFromTable() {
    GroupResults group = group(AgeGroup.W21A, finishedList(3));
    RatingSheet sheet = sheet(ranks(10, 10, 11));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("70"), result.comparativeRank());
  }

  // М21А: как и Ж21А, особая группа — Rсор не считается, ранг берётся из таблицы (ключ «21A» → 70).
  // ТР участников (10, 10, 11) есть, но не используются.
  @Test
  void menTwentyOneAGroupAlwaysTakesRankFromTable() {
    GroupResults group = group(AgeGroup.M21A, finishedList(3));
    RatingSheet sheet = sheet(ranks(10, 10, 11));

    GroupComparativeRank result = calculator.calculate(group, sheet, STATUS_COEFFICIENT);

    assertEquals(new BigDecimal("70"), result.comparativeRank());
  }

  // Значения таблицы «Ранг возрастной группы» из README: 10 лет - 10, 14 лет - 40, 55 лет - 50, 20 лет - 70, 35 лет - 70.
  @Test
  void ageGroupTableMatchesRules() {
    assertEquals(new BigDecimal("10"), fallback(AgeGroup.M10).comparativeRank());
    assertEquals(new BigDecimal("40"), fallback(AgeGroup.W14).comparativeRank());
    assertEquals(new BigDecimal("50"), fallback(AgeGroup.M55).comparativeRank());
    assertEquals(new BigDecimal("70"), fallback(AgeGroup.W20).comparativeRank());
    assertEquals(new BigDecimal("70"), fallback(AgeGroup.M35).comparativeRank());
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
