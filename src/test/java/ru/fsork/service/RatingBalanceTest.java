package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.Competition;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.Gender;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.StartType;

// Проверки баланса формулы Ri = (t_сравнит / t_участника) × Rсор × (1 − k × (S − 1) / (N − 1)) и ТР.
// Во всех тестах Rсор берётся из ТР предыдущего протокола; ТР лидера листа = 100.
// Для изоляции одного множителя используется k = 0 там, где третий множитель не нужен.
class RatingBalanceTest {

  // Коэффициент статуса 1,00 — нейтральный множитель: Rсор = средний ТР лучших без поправки уровня.
  private static final BigDecimal STATUS_COEFFICIENT = new BigDecimal("1.00");
  // Раздельный старт (README 3): k = 0,15.
  private static final BigDecimal SEPARATE_START_K = new BigDecimal("0.15");
  // k = 0 отключает третий множитель: (1 − 0 × …) = 1.
  private static final BigDecimal NO_PLACE_PENALTY = BigDecimal.ZERO;
  // Ранг возрастной группы М18 из таблицы README 4.1: 65. Используется, когда ТР в листе нет.
  private static final BigDecimal M18_TABLE_RANK = new BigDecimal("65");

  private final ParticipantRankCalculator participantCalculator = new ParticipantRankCalculator();
  private final CompetitionRankCalculator competitionCalculator = new CompetitionRankCalculator();

  // Множитель 1: при N финишировавших t_сравнит — среднее ⌊0,67 × N⌋ лучших (округление вниз, но не меньше 1).
  // Времена: 600, 610, 620, … с. Среднее b лучших = 600 + 5 × (b − 1). Ri лидера = 65 × среднее / 600 (k = 0).
  // Примеры: N = 9 → b = 6, среднее 625; N = 12 → b = 8, среднее 635; N = 2 → b = 1, среднее 600.
  @Test
  void comparativeTimeUsesTwoThirdsOfFinishers() {
    for (int finishers = 1; finishers <= 30; finishers++) {
      List<ParticipantResult> participants = new ArrayList<>();
      for (int place = 1; place <= finishers; place++) {
        participants.add(finished("p" + place, place, 600 + 10L * (place - 1)));
      }
      int best = Math.max(1, 2 * finishers / 3);
      BigDecimal average = BigDecimal.valueOf(600 + 5L * (best - 1));
      BigDecimal expected = average.multiply(M18_TABLE_RANK).divide(BigDecimal.valueOf(600), 2, RoundingMode.HALF_UP);

      RatingEntry leader = find(calculate(participants, List.of(), NO_PLACE_PENALTY), "p1");

      assertEquals(0, expected.compareTo(leader.currentRank()),
          "При " + finishers + " финишировавших ожидался Ri лидера " + expected + " (лучших " + best + "), получен "
              + leader.currentRank());
    }
  }

  // Множитель 1 на границе 75%: в группе 12 финишёров, 75% = 9 место. Участник на 9 месте бежит 648 с.
  // Лучшие ⌊0,67 × 12⌋ = 8 участников: 600, 606, 612, 618, 624, 630, 636, 642 → среднее 4968 / 8 = 621 с.
  // Отношение времён 621 / 648 = 0,958. Допуск ±5% от 1: коридор 0,95 … 1,05.
  // Rсор без ТР берётся из таблицы М18 = 65, k = 0, поэтому Ri / 65 = отношение времён.
  @Test
  void participantAtSeventyFivePercentOfFieldHasTimeRatioNearOne() {
    List<ParticipantResult> participants = new ArrayList<>();
    long[] times = {600, 606, 612, 618, 624, 630, 636, 642, 648, 660, 690, 720};
    for (int place = 1; place <= times.length; place++) {
      participants.add(finished("p" + place, place, times[place - 1]));
    }

    RatingEntry seventyFivePercent = find(calculate(participants, List.of(), NO_PLACE_PENALTY), "p9");

    double ratio = seventyFivePercent.currentRank().doubleValue() / M18_TABLE_RANK.doubleValue();
    assertTrue(ratio >= 0.95 && ratio <= 1.05,
        () -> "Отношение времён на 75% месте должно быть около 1 (±5%), получено " + ratio);
  }

  // Rсор не зависит от взаимного расположения участников группы в протоколе: тот же состав ТР (100 … 20),
  // три варианта мест (по порядку, обратный и перемешанный). Топ-3 по ТР (⌊0,34 × 9⌋ = 3): 100 + 90 + 80 = 270;
  // среднее 270 / 3 = 90; Rсор = 90 × 1,00 = 90,00 во всех трёх случаях.
  @Test
  void competitionRankDoesNotChangeWhenPositionsOfGroupChange() {
    RatingSheet sheet = sheet(ratingsOf(100, 90, 80, 70, 60, 50, 40, 30, 20));
    int[][] placesVariants = {
        {1, 2, 3, 4, 5, 6, 7, 8, 9},
        {9, 8, 7, 6, 5, 4, 3, 2, 1},
        {4, 7, 1, 9, 2, 5, 8, 3, 6}};

    for (int[] places : placesVariants) {
      List<ParticipantResult> participants = new ArrayList<>();
      for (int i = 0; i < places.length; i++) {
        participants.add(finished("p" + (i + 1), places[i], 600 + 10L * places[i]));
      }

      BigDecimal rank = competitionCalculator.calculate(group(AgeGroup.M18, participants), sheet, STATUS_COEFFICIENT)
          .comparativeRank();

      assertEquals(0, new BigDecimal("90.00").compareTo(rank),
          () -> "Rсор должен быть 90,00 при любых местах, получено " + rank);
    }
  }

  // Rсор берётся из ТР предыдущего протокола (лист до старта), а не из результатов текущего старта.
  // 9 финишёров (p1…p9, ТР 100 … 20), один не стартовавший p10 с ТР 1000 — он не входит в N.
  // N = 9 → 3 лучших ТР из предыдущего листа: (100 + 90 + 80) / 3 = 90 → сырой Rсор = 90,00.
  // Старт клубного кубка Карелии: коэффициент статуса 1,10 (CompetitionLevel) → Rсор = 90 × 1,10 = 99,00.
  // Все времена равны 600 с, поэтому отношение времён = 1, S = 1 → третий множитель = 1, Ri лидера p1 = Rсор = 99,00.
  // Если бы брались 7 лучших (среднее 70) или все 9 (среднее 60), значение было бы другим.
  @Test
  void competitionRankUsesThreeBestPreviousRatingsOfParticipantsCountedInProtocol() {
    List<RatingEntry> previous = ratingsOf(100, 90, 80, 70, 60, 50, 40, 30, 20);
    previous.add(rating("p10", "1000"));
    List<ParticipantResult> participants = new ArrayList<>();
    for (int place = 1; place <= 9; place++) {
      participants.add(finished("p" + place, place, 600));
    }
    participants.add(new ParticipantResult("p10", "Имя", "Фамилия", 2008, "Лидер",
        ParticipantStatus.DID_NOT_START, null, null));
    CompetitionProtocol protocol = protocol(group(AgeGroup.M18, participants));
    RatingSheets previousSheets = RatingSheets.of(RatingSeries.FOREST, previous);

    RatingSheets updated = new CurrentRankUpdateService().update(protocol, previousSheets, List.of());

    BigDecimal leaderRi = entryOf(updated, "p1").competitionRank();
    assertEquals(0, new BigDecimal("99.00").compareTo(leaderRi),
        () -> "Ri лидера должен быть Rсор 99,00 (3 лучших ТР предыдущего листа × 1,10), получено " + leaderRi);
  }

  // Хорошо пробежавшие (проигрыш победителю до 3%) получают Rсор × (t_сравнит / t) выше своего ТР, кроме лидера.
  // 10 финишёров, ТР (из предыдущего листа): 100, 92, 88, 81, 79, 74, 70, 66, 58, 45.
  // Rсор: топ-3 по ТР (⌊0,34 × 10⌋ = 3) = (100 + 92 + 88) / 3 = 93,33 → Rсор = 93,33 × 1,00 = 93,33.
  // t_сравнит: 6 лучших (⌊0,67 × 10⌋) → среднее 3659 / 6 = 609,83 с.
  // Времена p1…p6: 600, 604, 609, 612, 616, 618 (до 3% проигрыша). k = 0, третий множитель не используется.
  // Лидер p1: 609,83 / 600 × 93,33 = 94,86 — падение на 5,1% от ТР 100: его ТР выше среднего топ-3, поэтому Ri ниже.
  // p2…p6: 94,23; 93,46; 93,00; 92,40; 92,10 — все выше своего ТР (92, 88, 81, 79, 74).
  @Test
  void goodRunnersGetCompetitionRankAboveTheirCurrentRank() {
    long[] times = {600, 604, 609, 612, 616, 618, 640, 660, 690, 720};
    int[] currentRanks = {100, 92, 88, 81, 79, 74, 70, 66, 58, 45};
    List<ParticipantResult> participants = new ArrayList<>();
    List<RatingEntry> previous = new ArrayList<>();
    for (int place = 1; place <= times.length; place++) {
      participants.add(finished("p" + place, place, times[place - 1]));
      previous.add(rating("p" + place, String.valueOf(currentRanks[place - 1])));
    }

    List<RatingEntry> result = calculate(participants, previous, NO_PLACE_PENALTY);
    printGoodRunnersCalculation(participants, previous);

    assertEquals(new BigDecimal("94.86"), find(result, "p1").currentRank());
    for (int place = 2; place <= 6; place++) {
      RatingEntry entry = find(result, "p" + place);
      BigDecimal currentRank = new BigDecimal(currentRanks[place - 1]);
      assertTrue(entry.currentRank().compareTo(currentRank) > 0,
          () -> "Участник p" + entry.participantId() + " с ТР " + currentRank + " получил Ri " + entry.currentRank()
              + ", а должен быть выше ТР");
    }
  }

  private void printGoodRunnersCalculation(List<ParticipantResult> participants, List<RatingEntry> previous) {
    GroupResults group = group(AgeGroup.M18, participants);
    BigDecimal competitionRank = new CompetitionRankCalculator()
        .calculate(group, sheet(previous), STATUS_COEFFICIENT).comparativeRank();
    int bestCount = Math.max(1, participants.size() * 2 / 3);
    BigDecimal comparativeTime = BigDecimal.valueOf(participants.stream()
            .limit(bestCount)
            .mapToLong(result -> result.time().getSeconds())
            .average().orElseThrow());

    System.out.println("=== goodRunnersGetCompetitionRankAboveTheirCurrentRank ===");
    System.out.printf("N = %d, лучших для t_сравнит = %d%n", participants.size(), bestCount);
    System.out.printf("Rсор = %s%n", competitionRank);
    System.out.printf("t_сравнит = %s с%n", comparativeTime.setScale(2, RoundingMode.HALF_UP));
    for (ParticipantResult participant : participants) {
      BigDecimal time = BigDecimal.valueOf(participant.time().getSeconds());
      BigDecimal timeRatio = comparativeTime.divide(time, 4, RoundingMode.HALF_UP);
      BigDecimal ri = timeRatio.multiply(competitionRank).setScale(2, RoundingMode.HALF_UP);
      System.out.printf("%s: место %d, t = %s с, t_сравнит/t = %s, Rсор × отношение = %s, ТР = %s%n",
          participant.participantId(), participant.place(), time, timeRatio, ri,
          previous.stream().filter(entry -> entry.participantId().equals(participant.participantId()))
              .findFirst().orElseThrow().currentRank());
    }
  }

  // Лидер (1 место): множитель 3 = 0, поэтому Ri = (t_сравнит / t_лидера) × Rсор.
  // 10 финишёров: лучших ⌊0,67 × 10⌋ = 6, их времена 600, 610, 620, 630, 640, 650 → среднее 625 с → 625 / 600 = 1,0417.
  // Rсор: лучших ⌊0,3334 × 10⌋ = 3, ТР 100, 90, 80 → среднее 90 → Rсор = 90 × 1,00 = 90,00.
  // Ri = 1,0417 × 90,00 = 93,75 — ниже ТР лидера 100: высокий ТР падает, если Rсор ниже ТР.
  @Test
  void leaderWithHighRankDropsWhenCompetitionRankIsLower() {
    List<ParticipantResult> participants = new ArrayList<>();
    List<RatingEntry> previous = new ArrayList<>();
    for (int place = 1; place <= 10; place++) {
      participants.add(finished("p" + place, place, 600 + 10L * (place - 1)));
      previous.add(rating("p" + place, String.valueOf(100 - 10 * (place - 1))));
    }

    RatingEntry leader = find(calculate(participants, previous, SEPARATE_START_K), "p1");

    assertEquals(new BigDecimal("93.75"), leader.currentRank());
  }

  // Среднячок: 9 финишёров, ТР по местам: 100, 90, 85, 80, 70, 60, 50, 40, 30. Среднячок — 5 место, ТР 70, время 640 с.
  // Rсор: топ-3 = (100 + 90 + 85) / 3 = 91,67 → Rсор = 91,67 × 1,00 = 91,67.
  // Множитель 1: лучших 6 (⌊0,67 × 9⌋), среднее 625 с → 625 / 640 = 0,9766.
  // Множитель 3: k × (S − 1) / (N − 1) = 0,15 × 4 / 8 = 0,075 → (1 − 0,075) = 0,925.
  // Ri = 0,9766 × 91,67 × 0,925 = 82,81. Ri / ТР = 1,18.
  @Test
  void middleParticipantRankIsComputedFromAllThreeMultipliers() {
    int[] currentRanks = {100, 90, 85, 80, 70, 60, 50, 40, 30};
    List<ParticipantResult> participants = new ArrayList<>();
    List<RatingEntry> previous = new ArrayList<>();
    for (int place = 1; place <= currentRanks.length; place++) {
      participants.add(finished("p" + place, place, 600 + 10L * (place - 1)));
      previous.add(rating("p" + place, String.valueOf(currentRanks[place - 1])));
    }

    RatingEntry middle = find(calculate(participants, previous, SEPARATE_START_K), "p5");

    assertEquals(new BigDecimal("82.81"), middle.currentRank());
  }

  private List<RatingEntry> calculate(List<ParticipantResult> participants, List<RatingEntry> previous,
      BigDecimal k) {
    return participantCalculator.calculate(group(AgeGroup.M18, participants), sheet(previous), k,
        STATUS_COEFFICIENT);
  }

  private static RatingEntry find(List<RatingEntry> entries, String participantId) {
    return entries.stream()
        .filter(entry -> entry.participantId().equals(participantId))
        .findFirst()
        .orElseThrow();
  }

  private static RatingEntry entryOf(RatingSheets sheets, String participantId) {
    return sheets.entries().stream()
        .filter(entry -> entry.participantId().equals(participantId))
        .findFirst()
        .orElseThrow();
  }

  private static List<RatingEntry> ratingsOf(int... currentRanks) {
    List<RatingEntry> entries = new ArrayList<>();
    for (int i = 0; i < currentRanks.length; i++) {
      entries.add(rating("p" + (i + 1), String.valueOf(currentRanks[i])));
    }
    return entries;
  }

  private static RatingEntry rating(String id, String currentRank) {
    return new RatingEntry(id, "Имя", "Фамилия", 2008, "Лидер", AgeGroup.M18, new BigDecimal(currentRank));
  }

  private static RatingSheet sheet(List<RatingEntry> entries) {
    return new RatingSheet(RatingSeries.FOREST, Gender.MALE, entries);
  }

  private static CompetitionProtocol protocol(GroupResults group) {
    Competition competition = new Competition("Тестовый старт", LocalDate.of(2026, 5, 2), StartType.SEPARATE,
        RatingSeries.FOREST, CompetitionLevel.KARELIA_CLUB_CUP);
    return new CompetitionProtocol(competition, List.of(group));
  }

  private static GroupResults group(AgeGroup ageGroup, List<ParticipantResult> participants) {
    return new GroupResults(ageGroup, participants);
  }

  private static ParticipantResult finished(String id, int place, long seconds) {
    return new ParticipantResult(id, "Имя", "Фамилия", 2008, "Лидер", ParticipantStatus.FINISHED, place,
        Duration.ofSeconds(seconds));
  }
}
