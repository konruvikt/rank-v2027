package ru.fsork.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import ru.fsork.config.RatingConfig;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheet;

/**
 * Обновление текущего ранга (ТР) по результатам зачётного старта.
 */
public class CurrentRankUpdateService {

  private static final int RANK_SCALE = 2;
  private static final BigDecimal NEW_PARTICIPANT_RANK = BigDecimal.ZERO;

  private final BigDecimal newStartWeight = RatingConfig.newStartWeight();
  private final ParticipantRankCalculator participantRankCalculator = new ParticipantRankCalculator();
  private final SkipOrDnfPenaltyCalculator skipOrDnfPenaltyCalculator = new SkipOrDnfPenaltyCalculator();
  private final RatingNormalizer ratingNormalizer = new RatingNormalizer();
  private final AgeGroupValidator ageGroupValidator = new AgeGroupValidator();

  /**
   * Рассчитывает новый лист рейтинга по результатам старта.
   * Финишировавшие участники получают ТР_нов = (1 − α) × ТР_стар + α × Ri, где Ri рассчитывается по группам протокола.
   * Участники листа без результата (не стартовавшие, снятые, отсутствующие в протоколе) получают штраф ТР_нов = ТР_стар × (1 − β).
   * Участники, впервые финишировавшие, считаются с ТР_стар = 0.
   * Затем ТР каждого пола нормализуется так, чтобы лидер имел 100 баллов.
   *
   * @param protocol   протокол прошедшего старта
   * @param ratingSheet текущий лист рейтинга того же зачёта
   * @return новый лист рейтинга; участников не меньше, чем в исходном листе
   */
  public RatingSheet update(CompetitionProtocol protocol, RatingSheet ratingSheet) {
    Objects.requireNonNull(protocol, "Протокол соревнования не указан");
    Objects.requireNonNull(ratingSheet, "Лист рейтинга не указан");
    if (protocol.competition().series() != ratingSheet.series()) {
      throw new IllegalArgumentException("Зачёт протокола не совпадает с зачётом листа рейтинга");
    }
    Map<String, RatingEntry> comparativeEntries = comparativeEntriesOf(protocol, ratingSheet);
    Set<String> ratedIds = ratingSheet.entries().stream()
        .map(RatingEntry::participantId)
        .collect(Collectors.toSet());
    int competitionYear = protocol.competition().date().getYear();
    List<RatingEntry> updated = new ArrayList<>();
    for (RatingEntry entry : ratingSheet.entries()) {
      updated.add(updatedEntry(entry, comparativeEntries, ratingSheet, competitionYear));
    }
    comparativeEntries.values().stream()
        .filter(entry -> !ratedIds.contains(entry.participantId()))
        .map(this::newParticipantEntry)
        .forEach(updated::add);
    return new RatingSheet(ratingSheet.series(), ratingNormalizer.normalize(updated));
  }

  /**
   * Ri для всех финишировавших участников протокола, по участнику.
   */
  private Map<String, RatingEntry> comparativeEntriesOf(CompetitionProtocol protocol, RatingSheet ratingSheet) {
    BigDecimal k = protocol.competition().startType().coefficient();
    Map<String, RatingEntry> result = new LinkedHashMap<>();
    for (GroupResults group : protocol.groupResults()) {
      for (RatingEntry entry : participantRankCalculator.calculate(group, ratingSheet, k)) {
        if (result.putIfAbsent(entry.participantId(), entry) != null) {
          throw new IllegalArgumentException(
              "Участник " + entry.lastName() + " " + entry.firstName() + " указан в протоколе более одного раза");
        }
      }
    }
    return result;
  }

  private RatingEntry updatedEntry(
      RatingEntry entry, Map<String, RatingEntry> comparativeEntries, RatingSheet ratingSheet, int competitionYear) {
    RatingEntry comparative = comparativeEntries.get(entry.participantId());
    if (comparative == null) {
      return entry.withCurrentRank(skipOrDnfPenaltyCalculator.calculate(entry.participantId(), ratingSheet));
    }
    if (comparative.group() != entry.group()) {
      ageGroupValidator.validate(entry.lastName() + " " + entry.firstName(), comparative.group(),
          entry.birthYear(), competitionYear);
    }
    return entry.withProtocolData(comparative)
        .withCurrentRank(weightedRank(entry.currentRank(), comparative.currentRank()));
  }

  private BigDecimal weightedRank(BigDecimal previousRank, BigDecimal comparativeRank) {
    return BigDecimal.ONE.subtract(newStartWeight).multiply(previousRank)
        .add(newStartWeight.multiply(comparativeRank))
        .setScale(RANK_SCALE, RoundingMode.HALF_UP);
  }

  private RatingEntry newParticipantEntry(RatingEntry comparative) {
    return comparative.withCurrentRank(weightedRank(NEW_PARTICIPANT_RANK, comparative.currentRank()));
  }
}
