package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.Competition;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.Gender;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RankCalculationDetails;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.StartType;

// Окно в этих тестах задано явно: 3 старта, минимальный коэффициент 0,5, доля лучших 0,5.
// Коэффициенты: текущий старт 1; предыдущий 0,75; самый старый в окне 0,5. n = ceil(0,5 × число стартов в окне).
// Ri участника в текущем старте — по старой формуле (ParticipantRankCalculator / CompetitionRankCalculator)
// с актуальным ТР из предыдущего старта (previousRating).
class CurrentRankUpdateServiceTest {

  private final CurrentRankUpdateService service = new CurrentRankUpdateService(
      new RatingWindowCalculator(3, new BigDecimal("0.5"), new BigDecimal("0.5")));

  // p1 не выступал в текущем старте: его Ri = 0. История (от старого к новому): Ri 100 и Ri 100.
  // Окно (от нового к старому): текущий 0 × 1; предыдущий 100 × 0,75 = 75; самый старый 100 × 0,5 = 50.
  // n = ceil(0,5 × 3) = 2 → лучшие 75 и 50 → сырой ТР = (75 + 50) / 2 = 62,50. Единственный участник листа — лидер → ТР = 100,00.
  @Test
  void participantWithoutStartGetsWindowAverageWithZeroForCurrentStart() {
    RatingSheets previous = sheet(RatingSeries.FOREST, rating("p1", AgeGenderGroup.M18, "50"));
    List<RatingSheets> history = List.of(
        sheet(RatingSeries.FOREST, cached("p1", AgeGenderGroup.M18, "100", "100")),
        sheet(RatingSeries.FOREST, cached("p1", AgeGenderGroup.M18, "100", "100")));

    RatingSheets result = service.update(protocol(StartType.SEPARATE, RatingSeries.FOREST), previous, history);

    assertEquals(List.of("100.00х0.75", "100.00х0.50"), formattedWindowRanksOf(result, "p1"));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "p1"));
    assertEquals(new BigDecimal("0.00"), competitionRankOf(result, "p1"));
  }

  // Единственный финишёр M18: ТР = 100,00 → лидер листа нормируется до 100,00. Ri = 110,00.
  // Rсор = 100 × 1,10 = 110,00 (коэффициент статуса клубного кубка, CompetitionLevel). Одиночный финишёр: Ri = 1 × 110 × (1 − 0,15 × 0 / 1) = 110,00.
  // История пуста → окно из одного старта, n = 1 → ТР = 110,00 → нормировка лидера до 100,00.
  @Test
  void competitionRankOfFinisherIsCalculatedFromActualPreviousRating() {
    RatingSheets previous = sheet(RatingSeries.FOREST, rating("p1", AgeGenderGroup.M18, "100"));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("p1", 1, 100)));

    RatingSheets result = service.update(protocol, previous, List.of());

    assertEquals(new BigDecimal("110.00"), competitionRankOf(result, "p1"));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "p1"));
  }

  // Участник p1 с историей: окно (от нового к старому) — текущий Ri 100 × 1; предыдущий Ri 200 × 0,75 = 150;
  // самый старый Ri 400 × 0,5 = 200. n = 2 → лучшие 200 и 150 → сырой ТР = (200 + 150) / 2 = 175,00.
  // Единственный участник листа — лидер → ТР = 100,00 после нормировки. Сырой ТР хранится рядом с нормированным.
  @Test
  void rawRankBeforeNormalizationIsKeptNextToNormalizedRank() {
    RatingSheets previous = sheet(RatingSeries.FOREST, rating("p1", AgeGenderGroup.M18, "100"));
    List<RatingSheets> history = List.of(
        sheet(RatingSeries.FOREST, cached("p1", AgeGenderGroup.M18, "400", "400")),
        sheet(RatingSeries.FOREST, cached("p1", AgeGenderGroup.M18, "200", "200")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("p1", 1, 100)));

    RatingSheets result = service.update(protocol, previous, history);

    assertEquals(new BigDecimal("175.00"), entryOf(result, "p1").rawCurrentRank());
    assertEquals(new BigDecimal("100.00"), rankOf(result, "p1"));
  }

  // Колонка «Ранг предыдущих стартов» хранит только прошлые старты окна (без текущего): Ri 100 × 0,75 и Ri 100 × 0,5 — в формате «Ri х k».
  // Текущий старт (Ri 103, позиция 0) не попадает в колонку, но участвует в расчёте ТР.
  @Test
  void weightedRanksOfWindowAreStoredPerParticipantWithoutNormalization() {
    RatingSheets previous = sheet(RatingSeries.FOREST, rating("p1", AgeGenderGroup.M18, "100"));
    List<RatingSheets> history = List.of(sheet(RatingSeries.FOREST, cached("p1", AgeGenderGroup.M18, "100", "100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("p1", 1, 100)));

    RatingSheets result = service.update(protocol, previous, history);

    assertEquals(List.of("100.00х0.75"), formattedWindowRanksOf(result, "p1"));
  }

  // Текущий старт и две записи истории для p1 (от старого к новому): текущий Ri 110 (Rсор клубного кубка 100 × 1,10); предыдущий Ri 100; самый старый Ri 200.
  // Взвешенные значения: 110 × 1 = 110; 100 × 0,75 = 75; 200 × 0,5 = 100. n = 2 → сырой ТР = (110 + 100) / 2 = 105,00.
  // В колонку «Ранг предыдущих стартов» попадают только прошлые старты: 100 × 0,75 и 200 × 0,5.
  // Единственный участник листа — лидер → ТР = 100,00.
  @Test
  void olderStartsAreWeightedByWindowCoefficientsAndCurrentStartIsIncluded() {
    RatingSheets previous = sheet(RatingSeries.FOREST, rating("p1", AgeGenderGroup.M18, "100"));
    List<RatingSheets> history = List.of(
        sheet(RatingSeries.FOREST, cached("p1", AgeGenderGroup.M18, "200", "200")),
        sheet(RatingSeries.FOREST, cached("p1", AgeGenderGroup.M18, "100", "100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("p1", 1, 100)));

    RatingSheets result = service.update(protocol, previous, history);

    assertEquals(List.of("100.00х0.75", "200.00х0.50"), formattedWindowRanksOf(result, "p1"));
    assertEquals(new BigDecimal("110.00"), competitionRankOf(result, "p1"));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "p1"));
  }

  // Участник без листа и без истории: Rсор = ранг возрастной группы M18 = 65 (application.yml, ключ 18) × 1,10 (клубный кубок) = 71,50.
  // Одиночный финишёр: Ri = 71,50; сырой ТР = Ri; единственный участник листа — лидер → ТР = 100,00.
  @Test
  void newcomerWithoutHistoryTakesCompetitionRankAsCurrentRank() {
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("newcomer", 1, 100)));

    RatingSheets result = service.update(protocol, sheet(RatingSeries.FOREST), List.of());

    assertEquals(new BigDecimal("71.50"), competitionRankOf(result, "newcomer"));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "newcomer"));
  }

  // Новые участники попадают на лист своего пола. Ранги по возрастным группам из application.yml:
  // M18 → 65, W20 → 70, с коэффициентом клубного кубка 1,10 Ri = 71,50 и 77,00. Мужской лист содержит только newman, женский — только newwoman.
  // Каждый из них — лидер своего листа, поэтому ТР = 100,00 после нормировки.
  @Test
  void newParticipantsAreAddedToSheetOfTheirOwnGender() {
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("newman", 1, 100)),
        group(AgeGenderGroup.W20, finished("newwoman", 1, 100)));

    RatingSheets result = service.update(protocol, sheet(RatingSeries.FOREST), List.of());

    assertEquals(List.of("newman"), idsOf(result.sheetOf(Gender.MALE)));
    assertEquals(List.of("newwoman"), idsOf(result.sheetOf(Gender.FEMALE)));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "newman"));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "newwoman"));
  }

  // Участник p1 в листе: М16, год рождения 2010 (допустим в М16: 2026 − 16 = 2010), ТР 100.
  // В этом старте выступил в М18: 2010 ≥ 2008, для М18 год допустим. Группа в листе обновляется на М18.
  // Rсор = 100 × 1,10 = 110,00; единственный финишёр → Ri = 110,00; единственный участник листа — лидер → ТР = 100,00.
  @Test
  void changedGroupIsValidatedBySheetBirthYearAndNewGroupIsTakenIntoSheet() {
    RatingSheets previous = sheet(RatingSeries.FOREST, new RatingEntry("p1", "Имя", "Фамилия", 2010, "Лидер",
        AgeGenderGroup.M16, new BigDecimal("100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("p1", 1, 100, 2010, "Лидер")));

    RatingEntry updated = entryOf(service.update(protocol, previous, List.of()), "p1");

    assertEquals(AgeGenderGroup.M18, updated.group());
    assertEquals(Integer.valueOf(2010), updated.birthYear());
    assertEquals(new BigDecimal("100.00"), updated.currentRank());
  }

  // Участник p2 в листе: М20, год рождения 2006. В этом старте выступил в М18: для М18 нужен год не раньше 2008.
  // Расчёт не выполняется, сообщаем понятной ошибкой с группой и годом рождения из листа.
  @Test
  void changedGroupWithSheetBirthYearOutsideNewGroupIsRejected() {
    RatingSheets previous = sheet(RatingSeries.FOREST, new RatingEntry("p2", "Имя", "Фамилия", 2006, "Лидер",
        AgeGenderGroup.M20, new BigDecimal("100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("p2", 1, 100, 2006, "Лидер")));

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> service.update(protocol, previous, List.of()));

    assertTrue(error.getMessage().contains("М18"), error.getMessage());
    assertTrue(error.getMessage().contains("2006"), error.getMessage());
  }

  // Год рождения в протоколе не влияет на лист: p1 в М16 с годом 2010 в листе, в протоколе указан 2005.
  // Группа не меняется, проверка не запускается, год остаётся 2010 из листа.
  @Test
  void birthYearFromProtocolIsIgnoredForExistingParticipant() {
    RatingSheets previous = sheet(RatingSeries.FOREST, new RatingEntry("p1", "Имя", "Фамилия", 2010, "Лидер",
        AgeGenderGroup.M16, new BigDecimal("100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M16, finished("p1", 1, 100, 2005, "Лидер")));

    RatingEntry updated = entryOf(service.update(protocol, previous, List.of()), "p1");

    assertEquals(Integer.valueOf(2010), updated.birthYear());
  }

  // Группа М10 участвует в расчёте (раздел 3.2 README). Листа нет → Rсор = ранг возрастной группы 10 = 10 (application.yml) × 1,10 = 11,00.
  // Одиночный финишёр: Ri = 11,00; сырой ТР = 11,00; единственный участник листа — лидер → ТР = 100,00.
  @Test
  void groupM10IsIncludedInRanking() {
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M10, finished("kid", 1, 100)));

    RatingSheets result = service.update(protocol, sheet(RatingSeries.FOREST), List.of());

    assertEquals(new BigDecimal("100.00"), rankOf(result, "kid"));
  }

  // Участник p1 есть в листе (год 2010, команда «Лидер», ТР 100); в протоколе он выступил за «Istoc» с годом 1990.
  // Команда обновляется по протоколу, год рождения остаётся 2010 из листа.
  @Test
  void teamIsTakenFromProtocolAndBirthYearIsKeptFromSheet() {
    RatingSheets previous = sheet(RatingSeries.FOREST, new RatingEntry("p1", "Имя", "Фамилия", 2010, "Лидер",
        AgeGenderGroup.M18, new BigDecimal("100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("p1", 1, 100, 1990, "Istoc")));

    RatingEntry updated = entryOf(service.update(protocol, previous, List.of()), "p1");

    assertEquals(Integer.valueOf(2010), updated.birthYear());
    assertEquals("Istoc", updated.team());
  }

  // Новый участник (его не было в листе) получает год рождения и команду из протокола.
  @Test
  void newParticipantGetsBirthYearAndTeamFromProtocol() {
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("newcomer", 1, 100, 2009, "Лидер")));

    RatingEntry created = entryOf(service.update(protocol, sheet(RatingSeries.FOREST), List.of()), "newcomer");

    assertEquals(Integer.valueOf(2009), created.birthYear());
    assertEquals("Лидер", created.team());
  }

  // Протокол другого зачёта не может обновить лист ранга: сообщаем понятной ошибкой.
  @Test
  void protocolOfAnotherSeriesIsRejectedWithRussianMessage() {
    RatingSheets previous = sheet(RatingSeries.PARK, rating("p1", AgeGenderGroup.M18, "100"));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("p1", 1, 100)));

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.update(protocol, previous, List.of()));

    assertEquals("Зачёт протокола не совпадает с зачётом листа ранга", exception.getMessage());
  }

  // p1 был в листе (ТР 50), в текущем старте не стартовал и истории окна нет: окно из одного старта с Ri = 0 → ТР = 0,00.
  // Участник с ТР 0 исключается из ранга. p2 финишировал: Ri = 100,00, единственный участник листа — лидер → ТР = 100,00.
  @Test
  void participantWithZeroRankIsExcludedFromSheet() {
    RatingSheets previous = sheet(RatingSeries.FOREST, rating("p1", AgeGenderGroup.M18, "50"),
        rating("p2", AgeGenderGroup.M18, "100"));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("p2", 1, 100)));

    RatingSheets result = service.update(protocol, previous, List.of());

    assertEquals(List.of("p2"), idsOf(result.sheetOf(Gender.MALE)));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "p2"));
  }

  @Test
  void nullProtocolIsRejected() {
    assertThrows(NullPointerException.class,
        () -> service.update(null, sheet(RatingSeries.FOREST), List.of()));
  }

  @Test
  void nullPreviousRatingIsRejected() {
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST);

    assertThrows(NullPointerException.class, () -> service.update(protocol, null, List.of()));
  }

  // p1 финишировал (ТР 100), p2 не стартовал, но в окне есть его прошлый Ri 100 (k 0,75 → 75): ТР p2 = 75,00 > 0, он остаётся в ранге.
  // Детали расчёта есть у p1: первый множитель = 600 / 600 = 1, Rсор = 100 × 1,10 = 110,00,
  // третий множитель = 1 (один финишёр: S = 1, N принимается 2).
  // У p2 деталей нет: в этом старте ему Ri не рассчитывался.
  @Test
  void calculationDetailsAreKeptOnlyForParticipantsWhoRanInStart() {
    RatingSheets previous = sheet(RatingSeries.FOREST, rating("p1", AgeGenderGroup.M18, "100"),
        rating("p2", AgeGenderGroup.M18, "50"));
    List<RatingSheets> history = List.of(sheet(RatingSeries.FOREST, cached("p2", AgeGenderGroup.M18, "50", "100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGenderGroup.M18, finished("p1", 1, 600), didNotStart("p2")));

    RatingSheets result = service.update(protocol, previous, history);

    RankCalculationDetails details = entryOf(result, "p1").calculationDetails();
    assertEquals(0, BigDecimal.ONE.compareTo(details.timeRatio()));
    assertEquals(0, new BigDecimal("110.00").compareTo(details.comparativeRank()));
    assertEquals(0, BigDecimal.ONE.compareTo(details.placeMultiplier()));
    assertNull(entryOf(result, "p2").calculationDetails());
  }

  private static BigDecimal rankOf(RatingSheets sheet, String participantId) {
    return entryOf(sheet, participantId).currentRank();
  }

  private static List<String> formattedWindowRanksOf(RatingSheets sheet, String participantId) {
    return entryOf(sheet, participantId).previousWindowRanks().stream()
        .map(windowRank -> windowRank.competitionRank().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
            + "х" + windowRank.coefficient().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString())
        .toList();
  }

  private static BigDecimal competitionRankOf(RatingSheets sheet, String participantId) {
    return entryOf(sheet, participantId).competitionRank();
  }

  private static RatingEntry entryOf(RatingSheets sheet, String participantId) {
    return sheet.entries().stream()
        .filter(entry -> entry.participantId().equals(participantId))
        .findFirst()
        .orElseThrow();
  }

  private static RatingSheets sheet(RatingSeries series, RatingEntry... entries) {
    return RatingSheets.of(series, List.of(entries));
  }

  private static List<String> idsOf(RatingSheet sheet) {
    return sheet.entries().stream().map(RatingEntry::participantId).toList();
  }

  private static RatingEntry rating(String id, AgeGenderGroup group, String currentRank) {
    return new RatingEntry(id, "Имя", "Фамилия", 2000, "Лидер", group, new BigDecimal(currentRank));
  }

  // Запись истории: ТР и Ri (кэш) предыдущего старта.
  private static RatingEntry cached(String id, AgeGenderGroup group, String currentRank, String competitionRank) {
    return new RatingEntry(id, "Имя", "Фамилия", 2000, "Лидер", group,
        new BigDecimal(currentRank), new BigDecimal(competitionRank));
  }

  private static CompetitionProtocol protocol(StartType startType, RatingSeries series, GroupResults... groups) {
    Competition competition = new Competition(
        "Тестовые соревнования", LocalDate.of(2026, 1, 1), startType, series,
        CompetitionLevel.KARELIA_CLUB_CUP);
    return new CompetitionProtocol(competition, List.of(groups));
  }

  private static GroupResults group(AgeGenderGroup group, ParticipantResult... participants) {
    return new GroupResults(group, List.of(participants));
  }

  private static ParticipantResult finished(String id, int place, long seconds) {
    return finished(id, place, seconds, 2000, "Лидер");
  }

  private static ParticipantResult finished(String id, int place, long seconds, Integer birthYear, String team) {
    return new ParticipantResult(id, "Имя", "Фамилия", birthYear, team, ParticipantStatus.FINISHED, place,
        Duration.ofSeconds(seconds));
  }

  private static ParticipantResult didNotStart(String id) {
    return new ParticipantResult(id, "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DID_NOT_START, null, null);
  }
}
