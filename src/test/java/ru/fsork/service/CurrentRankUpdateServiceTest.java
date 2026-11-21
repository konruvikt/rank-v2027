package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.Competition;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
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
    RatingSheet sheet = sheet(RatingSeries.FOREST,
        rating("p1", AgeGroup.M18, "100"),
        rating("p2", AgeGroup.M18, "50"),
        rating("p3", AgeGroup.M18, "80"),
        rating("p4", AgeGroup.M18, "60"));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("p1", 1, 100), finished("p2", 2, 110), dnf("p3")));

    RatingSheet result = service.update(protocol, sheet);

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
    RatingSheet sheet = sheet(RatingSeries.FOREST);
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("newcomer", 1, 100)));

    RatingSheet result = service.update(protocol, sheet);

    assertEquals(1, result.entries().size());
    assertEquals(new BigDecimal("100.00"), rankOf(result, "newcomer"));
  }

  // Группы МЖ10 участвуют в расчёте (раздел 3.2 README). Листа нет → Rсор = ранг возрастной группы M10 = 40.
  // Один финишёр → N = 2, Ri = 1 × 40 × 1 = 40,00; ТР_нов = 0,2 × 40 = 8,00; нормализация лидера → 100,00.
  @Test
  void groupM10IsIncludedInRanking() {
    RatingSheet sheet = sheet(RatingSeries.FOREST);
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M10, finished("kid", 1, 100)));

    RatingSheet result = service.update(protocol, sheet);

    assertEquals(new BigDecimal("100.00"), rankOf(result, "kid"));
  }

  // Мужской и женский рейтинги нормализуются отдельно, у каждого свой лидер со 100 баллами.
  // M18 p1 (ТР 100), финишировал один: Rсор = 100 × 1,03 = 103,00; Ri = 103,00; ТР_нов = 0,8 × 100 + 0,2 × 103 = 100,60.
  // W18 w1 (ТР 40), финишировала одна: Rсор = 40 × 1,03 = 41,20; Ri = 41,20; ТР_нов = 0,8 × 40 + 0,2 × 41,20 = 40,24.
  // Общая нормализация по 100,60 дала бы w1 = 40,00; раздельная даёт w1 = 100,00.
  @Test
  void maleAndFemaleRatingsAreNormalizedSeparately() {
    RatingSheet sheet = sheet(RatingSeries.FOREST,
        rating("p1", AgeGroup.M18, "100"),
        rating("w1", AgeGroup.W18, "40"));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("p1", 1, 100)),
        group(AgeGroup.W18, finished("w1", 1, 120)));

    RatingSheet result = service.update(protocol, sheet);

    assertEquals(new BigDecimal("100.00"), rankOf(result, "p1"));
    assertEquals(new BigDecimal("100.00"), rankOf(result, "w1"));
  }

  // Протокол другого зачёта не может обновить лист рейтинга: сообщаем понятной ошибкой.
  @Test
  void protocolOfAnotherSeriesIsRejectedWithRussianMessage() {
    RatingSheet sheet = sheet(RatingSeries.PARK, rating("p1", AgeGroup.M18, "100"));
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST,
        group(AgeGroup.M18, finished("p1", 1, 100)));

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.update(protocol, sheet));

    assertEquals("Зачёт протокола не совпадает с зачётом листа рейтинга", exception.getMessage());
  }

  @Test
  void nullProtocolIsRejected() {
    RatingSheet sheet = sheet(RatingSeries.FOREST);

    assertThrows(NullPointerException.class, () -> service.update(null, sheet));
  }

  @Test
  void nullRatingSheetIsRejected() {
    CompetitionProtocol protocol = protocol(StartType.SEPARATE, RatingSeries.FOREST);

    assertThrows(NullPointerException.class, () -> service.update(protocol, null));
  }

  private static BigDecimal rankOf(RatingSheet sheet, String participantId) {
    return sheet.entries().stream()
        .filter(entry -> entry.participantId().equals(participantId))
        .findFirst()
        .map(RatingEntry::currentRank)
        .orElseThrow();
  }

  private static RatingSheet sheet(RatingSeries series, RatingEntry... entries) {
    return new RatingSheet(series, List.of(entries));
  }

  private static RatingEntry rating(String id, AgeGroup group, String currentRank) {
    return new RatingEntry(id, "Имя", "Фамилия", group, new BigDecimal(currentRank));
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
    return new ParticipantResult(id, "Имя", "Фамилия", ParticipantStatus.FINISHED, place,
        Duration.ofSeconds(seconds));
  }

  private static ParticipantResult dnf(String id) {
    return new ParticipantResult(id, "Имя", "Фамилия", ParticipantStatus.DNF, null, null);
  }
}
