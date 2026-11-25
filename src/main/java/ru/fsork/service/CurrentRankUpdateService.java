package ru.fsork.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.RankCalculationDetails;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;

/**
 * Обновление текущего ранга (ТР) по результатам старта.
 * <p>
 * Ri участника в старте — ранг соревнования по старой формуле (см. {@link ParticipantRankCalculator}).
 * ТР — среднее лучших значений Ri × коэффициент по окну последних стартов (см. {@link RatingWindowCalculator}).
 * Участник, не стартовавший в протоколе, получает Ri = 0 для этого старта.
 * ТР каждого листа затем нормируется: ТР лидера = 100 (см. {@link RatingNormalizer}).
 */
public class CurrentRankUpdateService {

  private static final BigDecimal NO_COMPETITION_RANK = new BigDecimal("0.00");

  private final RatingWindowCalculator windowCalculator;
  private final RatingNormalizer normalizer = new RatingNormalizer();
  private final ParticipantRankCalculator participantRankCalculator = new ParticipantRankCalculator();
  private final AgeGroupValidator ageGroupValidator = new AgeGroupValidator();

  public CurrentRankUpdateService() {
    this(RatingWindowCalculator.fromConfig());
  }

  CurrentRankUpdateService(RatingWindowCalculator windowCalculator) {
    this.windowCalculator = Objects.requireNonNull(windowCalculator, "Расчёт окна стартов не указан");
  }

  /**
   * Рассчитывает новый ранг зачёта по результатам старта. Каждый пол обновляется отдельно.
   *
   * @param protocol       протокол текущего старта
   * @param previousRating ранг, рассчитанный по предыдущему старту (его ТР — ТР для сравнения с Ri)
   * @param history        ранги предыдущих стартов от старого к новому, без текущего
   * @return новый ранг зачёта; Ri каждого участника записывается вместе с ТР
   */
  public RatingSheets update(CompetitionProtocol protocol, RatingSheets previousRating, List<RatingSheets> history) {
    Objects.requireNonNull(protocol, "Протокол соревнования не указан");
    Objects.requireNonNull(previousRating, "Ранг зачёта не указан");
    Objects.requireNonNull(history, "История стартов не указана");
    if (protocol.competition().series() != previousRating.series()) {
      throw new IllegalArgumentException("Зачёт протокола не совпадает с зачётом листа ранга");
    }
    return new RatingSheets(
        updateSheet(protocol, previousRating.male(), history),
        updateSheet(protocol, previousRating.female(), history));
  }

  private RatingSheet updateSheet(CompetitionProtocol protocol, RatingSheet previousSheet, List<RatingSheets> history) {
    Map<String, RatingEntry> comparativeEntries = comparativeEntriesOf(protocol, previousSheet);
    List<RatingSheet> historySheets = history.stream()
        .map(rating -> rating.sheetOf(previousSheet.gender()))
        .toList();
    Set<String> previousIds = previousSheet.entries().stream()
        .map(RatingEntry::participantId)
        .collect(Collectors.toSet());
    Set<String> participantIds = new LinkedHashSet<>(previousIds);
    participantIds.addAll(comparativeEntries.keySet());
    List<Map<String, BigDecimal>> starts = startsNewestFirst(comparativeEntries, historySheets);
    Map<String, BigDecimal> ratings = windowCalculator.ratingsOf(participantIds, starts);
    int competitionYear = protocol.competition().date().getYear();
    List<RatingEntry> updated = new ArrayList<>();
    for (RatingEntry entry : previousSheet.entries()) {
      updated.add(entryWithProtocolData(entry, comparativeEntries.get(entry.participantId()), competitionYear));
    }
    comparativeEntries.values().stream()
        .filter(entry -> !previousIds.contains(entry.participantId()))
        .forEach(updated::add);
    List<RatingEntry> withRatings = updated.stream()
        .map(entry -> entry
            .withCurrentRank(ratings.get(entry.participantId()))
            .withRawCurrentRank(ratings.get(entry.participantId()))
            .withCompetitionRank(competitionRankOf(entry.participantId(), comparativeEntries))
            .withPreviousWindowRanks(windowCalculator.windowRanksOf(entry.participantId(), starts).stream()
                .skip(1)
                .toList())
            .withCalculationDetails(detailsOf(entry.participantId(), comparativeEntries)))
        .toList();
    return new RatingSheet(previousSheet.series(), previousSheet.gender(),
        normalizer.normalize(withoutZeroRank(withRatings)));
  }

  /**
   * Участники с ТР 0 исключаются из ранга: за окно у них не набралось ни одного зачтённого результата.
   */
  private static List<RatingEntry> withoutZeroRank(List<RatingEntry> entries) {
    return entries.stream()
        .filter(entry -> entry.currentRank().signum() > 0)
        .toList();
  }

  /**
   * Ri финишировавших участников протокола по id. Участник, указанный дважды, — ошибка протокола.
   */
  private Map<String, RatingEntry> comparativeEntriesOf(CompetitionProtocol protocol, RatingSheet previousSheet) {
    BigDecimal k = protocol.competition().startType().coefficient();
    BigDecimal statusCoefficient = protocol.competition().level().statusCoefficient();
    Map<String, RatingEntry> result = new LinkedHashMap<>();
    for (GroupResults group : protocol.groupResults()) {
      if (group.group().gender() != previousSheet.gender()) {
        continue;
      }
      for (RatingEntry entry : participantRankCalculator.calculate(group, previousSheet, k, statusCoefficient)) {
        if (result.putIfAbsent(entry.participantId(), entry) != null) {
          throw new IllegalArgumentException(
              "Участник " + entry.lastName() + " " + entry.firstName() + " указан в протоколе более одного раза");
        }
      }
    }
    return result;
  }

  /**
   * Ri по всем стартам окна: сначала текущий старт, затем предыдущие от самого свежего к самому старому.
   */
  private static List<Map<String, BigDecimal>> startsNewestFirst(
      Map<String, RatingEntry> comparativeEntries, List<RatingSheet> historySheets) {
    List<Map<String, BigDecimal>> starts = new ArrayList<>();
    starts.add(comparativeEntries.values().stream()
        .collect(Collectors.toMap(RatingEntry::participantId, RatingEntry::currentRank)));
    for (int index = historySheets.size() - 1; index >= 0; index--) {
      starts.add(competitionRanksOf(historySheets.get(index)));
    }
    return starts;
  }

  private static Map<String, BigDecimal> competitionRanksOf(RatingSheet sheet) {
    return sheet.entries().stream()
        .collect(Collectors.toMap(RatingEntry::participantId,
            entry -> Objects.requireNonNullElse(entry.competitionRank(), NO_COMPETITION_RANK),
            (first, second) -> first));
  }

  private static BigDecimal competitionRankOf(String participantId, Map<String, RatingEntry> comparativeEntries) {
    RatingEntry comparative = comparativeEntries.get(participantId);
    return comparative == null ? NO_COMPETITION_RANK : comparative.currentRank();
  }

  private static RankCalculationDetails detailsOf(String participantId, Map<String, RatingEntry> comparativeEntries) {
    RatingEntry comparative = comparativeEntries.get(participantId);
    return comparative == null ? null : comparative.calculationDetails();
  }

  private RatingEntry entryWithProtocolData(RatingEntry entry, RatingEntry comparative, int competitionYear) {
    if (comparative == null) {
      return entry;
    }
    if (comparative.group() != entry.group()) {
      ageGroupValidator.validate(entry.lastName() + " " + entry.firstName(), comparative.group(),
          entry.birthYear(), competitionYear);
    }
    return entry.withProtocolData(comparative);
  }
}
