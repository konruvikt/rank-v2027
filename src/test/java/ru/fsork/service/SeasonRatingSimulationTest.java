package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheets;

// Симуляция сезона 2026: 12 стартов одной группы, рейтинг пересчитывается через CurrentRankUpdateService.
// Ожидание: Rсор и средний Ri финишёров примерно постоянны в течение сезона.
// Сравниваются средние первых 3 и последних 3 стартов, допуск ±5%.
class SeasonRatingSimulationTest {

  private static final int STARTS_IN_SEASON = 12;
  private static final int COMPARED_STARTS = 3;
  private static final double TOLERANCE = 0.05;
  private static final long SEED = 2026;

  @Test
  void competitionRankStaysAtSameLevelDuringSeason() {
    List<SeasonStart> starts = runSeason();

    assertLevelStable("Rсор", starts, start -> start.competitionRank().doubleValue());
  }

  @Test
  void averageCurrentRankOfFinishersStaysAtSameLevelDuringSeason() {
    List<SeasonStart> starts = runSeason();

    assertLevelStable("средний Ri финишёров", starts, start -> start.averageRi().doubleValue());
  }

  private static void assertLevelStable(String name, List<SeasonStart> starts,
      java.util.function.ToDoubleFunction<SeasonStart> value) {
    List<Double> values = starts.stream().mapToDouble(value).boxed().toList();
    double first = average(values.subList(0, COMPARED_STARTS));
    double last = average(values.subList(values.size() - COMPARED_STARTS, values.size()));
    double change = last / first - 1;

    assertTrue(Math.abs(change) <= TOLERANCE,
        () -> String.format("%s должен оставаться на одном уровне: среднее первых %d стартов %.2f, последних %d — %.2f "
            + "(изменение %.1f%%). Значения по стартам: %s", name, COMPARED_STARTS, first, COMPARED_STARTS, last,
            change * 100, values.stream().map(v -> String.format("%.2f", v)).toList()));
  }

  private List<SeasonStart> runSeason() {
    SeasonProtocolGenerator generator = new SeasonProtocolGenerator(SEED);
    CurrentRankUpdateService service = new CurrentRankUpdateService();
    CompetitionRankCalculator competitionCalculator = new CompetitionRankCalculator();
    RatingSheets previous = generator.initialRating();
    List<RatingSheets> history = new ArrayList<>();
    List<SeasonStart> starts = new ArrayList<>();

    for (int i = 0; i < STARTS_IN_SEASON; i++) {
      CompetitionProtocol protocol = generator.nextStart(LocalDate.of(2026, 3, 1).plusWeeks(2L * i));
      GroupResults group = protocol.groupResults().get(0);
      BigDecimal competitionRank = competitionCalculator.calculate(group, previous.male(),
          protocol.competition().level().statusCoefficient()).comparativeRank();

      RatingSheets updated = service.update(protocol, previous, history);
      starts.add(new SeasonStart(competitionRank, averageRiOfFinishers(updated, group)));

      history.add(updated);
      previous = updated;
    }
    return starts;
  }

  private static BigDecimal averageRiOfFinishers(RatingSheets sheets, GroupResults group) {
    Set<String> finishers = group.participants().stream()
        .filter(ParticipantResult::hasResult)
        .map(ParticipantResult::participantId)
        .collect(Collectors.toSet());
    List<BigDecimal> ri = sheets.male().entries().stream()
        .filter(entry -> finishers.contains(entry.participantId()))
        .map(RatingEntry::competitionRank)
        .toList();
    return BigDecimal.valueOf(ri.stream().mapToDouble(BigDecimal::doubleValue).average().orElseThrow());
  }

  private static double average(List<Double> values) {
    return values.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
  }

  private record SeasonStart(BigDecimal competitionRank, BigDecimal averageRi) {
  }
}
