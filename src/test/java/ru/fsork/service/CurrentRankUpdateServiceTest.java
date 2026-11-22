package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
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

class CurrentRankUpdateServiceTest {

  private final CurrentRankUpdateService service = new CurrentRankUpdateService();

  // α = 0,2 (rating.yml), β = 0,02, раздельный старт → k = 0,15.
  // Группа M18 в протоколе: p1 финишировал 1-м за 100 с, p2 — 2-м за 110 с, p3 снялся.
  // В листе рейтинга ещё p1 (ТР 100), p2 (ТР 50), p3 (ТР 80) и p4 (ТР 60), которого в протоколе нет (неучаствовавший).
  // Rсор: участников с учётом снятых 3 → топ-5 в ТР = все; (100 + 80 + 50) / 3 × 1,03 = 78,97.
  // Финишировавших 2 → 1 лучший, t_сравнит = 100 с; N = 2.
  // Ri(p1) = 100/100 × 78,97 × (1 − 0,15 × 0/1) = 78,97.
  // Ri(p2) = 100/110 × 78,97 × (1 − 0,15 × 1/1) = 61,02.
  // ТР_нов(p1) = 0,8 × 100 + 0,2 × 78,97 = 95,79.
  // ТР_нов(p2) = 0,8 × 50 + 0,2 × 61,02 = 52,20.
  // ТР_нов(p3) = 80 × 0,98 = 78,40; ТР_нов(p4) = 60 × 0,98 = 58,80.
  // Нормализация по лидеру 95,79 (множитель 100 / 95,79): p1 = 100,00; p2 = 54,49; p3 = 81,85; p4 = 58,80 × 100 / 95,79 = 61,384… → 61,38.
  @Test
  void rankIsUpdatedByWeightedFormulaAndNormalizedToLeaderHundred() {
    RatingSheets sheet = sheet(RatingSeries.FOREST,
        rating("p1", AgeGroup.M18, "100"),
        rating("p2", AgeGroup.M18, "50"),
        rating("p3", AgeGroup.M18, "80"),
        rating("p4", AgeGroup.M18, "60"));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("p1", 1, 100), finished("p2", 2, 110), dnf("p3")));

    RatingSheets result = service.update(protocol, sheet);

    assertEquals(4, result.entries().size());
    assertEquals(new BigDecimal("100.00"), rankOf(result, "p1"));
    assertEquals(new BigDecimal("54.49"), rankOf(result, "p2"));
    assertEquals(new BigDecimal("81.85"), rankOf(result, "p3"));
    assertEquals(new BigDecimal("61.38"), rankOf(result, "p4"));
  }

  // Участник, которого не было в листе, получает ТР_нов = α × Ri (ТР_стар принимается равным 0).
  // Группа M18 без листа: Rсор = ранг возрастной группы M18 = 80. Один финишёр → N = 2, Ri = 1 × 80 × 1 = 80,00.
  // ТР_нов = 0,2 × 80 = 16,00; он же лидер мужского листа → нормализация даёт 100,00.
  @Test
  void newParticipantWithoutPreviousRankGetsAlphaTimesRankAndBecomesLeader() {
    RatingSheets sheet = sheet(RatingSeries.FOREST);
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("newcomer", 1, 100)));

    RatingSheets result = service.update(protocol, sheet);

    assertEquals(1, result.entries().size());
    assertEquals(new BigDecimal("100.00"), rankOf(result, "newcomer"));
  }

  // Новые участники попадают на лист своего пола и нормализуются отдельно от другого пола.
  // Единственный финишёр M18 → Rсор = ранг возрастной группы M18 = 80; N = 2, Ri = 80; ТР_нов = 0,2 × 80 = 16 → лидер 100,00.
  // Единственная финишёрка W20 → Rсор = ранг возрастной группы W20 = 90; Ri = 90; ТР_нов = 0,2 × 90 = 18 → лидер 100,00.
  // Мужской лист содержит только newman, женский — только newwoman.
  @Test
  void newParticipantsAreAddedToSheetOfTheirOwnGender() {
    RatingSheets sheets = sheet(RatingSeries.FOREST);
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("newman", 1, 100)),
        group(AgeGroup.W20, finished("newwoman", 1, 100)));

    RatingSheets result = service.update(protocol, sheets);

    assertEquals(List.of("newman"), idsOf(result.sheetOf(Gender.MALE)));
    assertEquals(List.of("newwoman"), idsOf(result.sheetOf(Gender.FEMALE)));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "newman"));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "newwoman"));
  }

  // Участник p1 в листе: М16, год рождения 2010 (допустим в М16: 2026 − 16 = 2010), ТР 100.
  // В этом старте выступил в М18. Год рождения не меняется и проверяется по листу: 2010 ≥ 2008, в М18 допустим.
  // Группа в листе обновляется на М18. Единственный финишёр → Ri = 1 × 80 × 1 = 80 (ранг возрастной группы M18),
  // ТР_нов = 0,8 × 100 + 0,2 × 80 = 96; он же лидер листа → нормализация даёт 100,00.
  @Test
  void changedGroupIsValidatedBySheetBirthYearAndNewGroupIsTakenIntoSheet() {
    RatingSheets sheet = sheet(RatingSeries.FOREST, new RatingEntry("p1", "Имя", "Фамилия", 2010, "Лидер",
        AgeGroup.M16, new BigDecimal("100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("p1", 1, 100, 2010, "Лидер")));

    RatingEntry updated = entryOf(service.update(protocol, sheet), "p1");

    assertEquals(AgeGroup.M18, updated.group());
    assertEquals(Integer.valueOf(2010), updated.birthYear());
    assertEquals(new BigDecimal("100.00"), updated.currentRank());
  }

  // Участник p2 в листе: М20, год рождения 2006 (допустим в М20: 2026 − 20 = 2006). В этом старте выступил в М18.
  // Для М18 нужен год не раньше 2026 − 18 = 2008; год 2006 (уже 20 лет) не подходит. Расчёт не выполняется,
  // сообщаем понятной ошибкой с группой и годом рождения из листа.
  @Test
  void changedGroupWithSheetBirthYearOutsideNewGroupIsRejected() {
    RatingSheets sheet = sheet(RatingSeries.FOREST, new RatingEntry("p2", "Имя", "Фамилия", 2006, "Лидер",
        AgeGroup.M20, new BigDecimal("100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("p2", 1, 100, 2006, "Лидер")));

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> service.update(protocol, sheet));

    assertTrue(error.getMessage().contains("М18"));
    assertTrue(error.getMessage().contains("2006"));
  }

  // Год рождения в протоколе не влияет на лист. Участник p1 в М16 с годом 2010 в листе; в протоколе указан 2005.
  // Группа не меняется, проверка не запускается, год остаётся 2010 из листа.
  @Test
  void birthYearFromProtocolIsIgnoredForExistingParticipant() {
    RatingSheets sheet = sheet(RatingSeries.FOREST, new RatingEntry("p1", "Имя", "Фамилия", 2010, "Лидер",
        AgeGroup.M16, new BigDecimal("100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M16, finished("p1", 1, 100, 2005, "Лидер")));

    RatingEntry updated = entryOf(service.update(protocol, sheet), "p1");

    assertEquals(Integer.valueOf(2010), updated.birthYear());
  }

  // Группы МЖ10 участвуют в расчёте (раздел 3.2 README). Листа нет → Rсор = ранг возрастной группы M10 = 40.
  // Один финишёр → N = 2, Ri = 1 × 40 × 1 = 40,00; ТР_нов = 0,2 × 40 = 8,00; нормализация лидера → 100,00.
  @Test
  void groupM10IsIncludedInRanking() {
    RatingSheets sheet = sheet(RatingSeries.FOREST);
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M10, finished("kid", 1, 100)));

    RatingSheets result = service.update(protocol, sheet);

    assertEquals(new BigDecimal("100.00"), rankOf(result, "kid"));
  }

  // Мужской и женский рейтинги нормализуются отдельно, у каждого свой лидер со 100 баллами.
  // M18 p1 (ТР 100), финишировал один: Rсор = 100 × 1,03 = 103,00; Ri = 103,00; ТР_нов = 0,8 × 100 + 0,2 × 103 = 100,60.
  // W18 w1 (ТР 40), финишировала одна: Rсор = 40 × 1,03 = 41,20; Ri = 41,20; ТР_нов = 0,8 × 40 + 0,2 × 41,20 = 40,24.
  // Общая нормализация по 100,60 дала бы w1 = 40,00; раздельная даёт w1 = 100,00.
  @Test
  void maleAndFemaleRatingsAreNormalizedSeparately() {
    RatingSheets sheet = sheet(RatingSeries.FOREST,
        rating("p1", AgeGroup.M18, "100"),
        rating("w1", AgeGroup.W18, "40"));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("p1", 1, 100)),
        group(AgeGroup.W18, finished("w1", 1, 120)));

    RatingSheets result = service.update(protocol, sheet);

    assertEquals(new BigDecimal("100.00"), rankOf(result, "p1"));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "w1"));
  }

  // Участник p1 есть в листе (год 2010, команда «Лидер», ТР 100); в протоколе он выступил за «Istoc» с годом 1990.
  // Команда обновляется по протоколу, год рождения не меняется и остаётся 2010 из листа. Ri и ТР здесь не проверяем (см. тесты выше).
  @Test
  void teamIsTakenFromProtocolAndBirthYearIsKeptFromSheet() {
    RatingSheets sheet = sheet(RatingSeries.FOREST, new RatingEntry("p1", "Имя", "Фамилия", 2010, "Лидер",
        AgeGroup.M18, new BigDecimal("100")));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("p1", 1, 100, 1990, "Istoc")));

    RatingEntry updated = entryOf(service.update(protocol, sheet), "p1");

    assertEquals(Integer.valueOf(2010), updated.birthYear());
    assertEquals("Istoc", updated.team());
  }

  // Новый участник (его не было в листе) получает год рождения и команду из протокола.
  @Test
  void newParticipantGetsBirthYearAndTeamFromProtocol() {
    RatingSheets sheet = sheet(RatingSeries.FOREST);
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("newcomer", 1, 100, 2009, "Лидер")));

    RatingEntry created = entryOf(service.update(protocol, sheet), "newcomer");

    assertEquals(Integer.valueOf(2009), created.birthYear());
    assertEquals("Лидер", created.team());
  }

  // Протокол другого зачёта не может обновить лист рейтинга: сообщаем понятной ошибкой.
  @Test
  void protocolOfAnotherSeriesIsRejectedWithRussianMessage() {
    RatingSheets sheet = sheet(RatingSeries.PARK, rating("p1", AgeGroup.M18, "100"));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("p1", 1, 100)));

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.update(protocol, sheet));

    assertEquals("Зачёт протокола не совпадает с зачётом листа рейтинга", exception.getMessage());
  }

  @Test
  void nullProtocolIsRejected() {
    RatingSheets sheet = sheet(RatingSeries.FOREST);

    assertThrows(NullPointerException.class, () -> service.update(null, sheet));
  }

  @Test
  void nullRatingSheetIsRejected() {
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST);

    assertThrows(NullPointerException.class, () -> service.update(protocol, null));
  }

  private static BigDecimal rankOf(RatingSheets sheet, String participantId) {
    return entryOf(sheet, participantId).currentRank();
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

  private static RatingEntry rating(String id, AgeGroup group, String currentRank) {
    return new RatingEntry(id, "Имя", "Фамилия", 2000, "Лидер", group, new BigDecimal(currentRank));
  }

  private static CompetitionProtocol protocol(StartType startType, RatingSeries series, GroupResults... groups) {
    Competition competition = new Competition(
        "Тестовые соревнования", LocalDate.of(2026, 1, 1), startType, series,
        CompetitionLevel.KARELIA_CHAMPIONSHIP);
    return new CompetitionProtocol(competition, List.of(groups));
  }

  private static GroupResults group(AgeGroup group, ParticipantResult... participants) {
    return new GroupResults(group, List.of(participants));
  }

  private static ParticipantResult finished(String id, int place, long seconds) {
    return finished(id, place, seconds, 2000, "Лидер");
  }

  private static ParticipantResult finished(String id, int place, long seconds, Integer birthYear, String team) {
    return new ParticipantResult(id, "Имя", "Фамилия", birthYear, team, ParticipantStatus.FINISHED, place,
        Duration.ofSeconds(seconds));
  }

  private static ParticipantResult dnf(String id) {
    return new ParticipantResult(id, "Имя", "Фамилия", 2000, "Лидер", ParticipantStatus.DNF, null, null);
  }
}
