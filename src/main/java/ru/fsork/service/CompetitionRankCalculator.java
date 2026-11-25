package ru.fsork.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import ru.fsork.config.RatingConfig;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.GroupComparativeRank;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheet;

/**
 * Расчёт ранга соревнований Rсор для возрастной группы.
 */
public class CompetitionRankCalculator {

  private static final int RANK_SCALE = 2;

  private final BigDecimal topShare = RatingConfig.competitionRankTopShare();

  private final int maxTopCount = RatingConfig.competitionRankMaxTopCount();

  private final Map<String, BigDecimal> ageGroupRankTable = RatingConfig.ageGroupRank();

  /**
   * Рассчитывает Rсор как (средний ТР лучших участников группы, но не ниже ранга возрастной группы из таблицы)
   * × коэффициент статуса, округляя результат до двух знаков. Коэффициент статуса берётся из уровня соревнования
   * (раздел 4.2 README) и применяется всегда, в том числе к значению из таблицы.
   * Если средний ТР рассчитать невозможно (нет участников с ТР) или группа Ж21А, которую по ТР не рассчитываем,
   * за основу берётся значение из таблицы «Ранг возрастной группы».
   *
   * @param groupResults     результаты возрастной группы
   * @param ratingSheet      лист текущего ранга с ТР участников
   * @param statusCoefficient коэффициент статуса соревнования, например 0,85
   * @return ранг соревнований для группы
   */
  public GroupComparativeRank calculate(GroupResults groupResults, RatingSheet ratingSheet,
      BigDecimal statusCoefficient) {
    Objects.requireNonNull(groupResults, "Результаты группы не указаны");
    Objects.requireNonNull(ratingSheet, "Лист ранга не указан");
    Objects.requireNonNull(statusCoefficient, "Коэффициент статуса соревнования не указан");
    AgeGroup group = groupResults.group();
    BigDecimal tableRank = ageGroupRankTable.get(group.ageGroupRankKey());
    BigDecimal baseRank = group.isSpecialTwentyOneA()
        ? tableRank
        : baseRankOf(groupResults, ratingSheet, tableRank);
    BigDecimal rank = baseRank
        .multiply(statusCoefficient)
        .setScale(RANK_SCALE, RoundingMode.HALF_UP);
    return new GroupComparativeRank(group, rank);
  }

  /**
   * Средний ТР лучших участников, но не ниже табличного минимума. Если ТР нет, берётся табличное значение.
   */
  private BigDecimal baseRankOf(GroupResults groupResults, RatingSheet ratingSheet, BigDecimal tableRank) {
    List<ParticipantResult> competitors = countedParticipants(groupResults);
    List<BigDecimal> currentRanks = currentRanksOf(competitors, ratingSheet);
    if (currentRanks.isEmpty()) {
      return tableRank;
    }
    int topSize = Math.min(topCount(competitors.size()), currentRanks.size());
    return averageOf(currentRanks.subList(0, topSize)).max(tableRank);
  }

  /**
   * Участники, учитываемые при подсчёте: все, кроме не стартовавших. Снятые учитываются.
   */
  private static List<ParticipantResult> countedParticipants(GroupResults groupResults) {
    return groupResults.participants().stream()
        .filter(participant -> participant.status() != ParticipantStatus.DID_NOT_START)
        .toList();
  }

  /**
   * ТР учитываемых участников по убыванию.
   */
  private static List<BigDecimal> currentRanksOf(List<ParticipantResult> competitors, RatingSheet ratingSheet) {
    Map<String, BigDecimal> currentRankById = ratingSheet.entries().stream()
        .collect(Collectors.toMap(RatingEntry::participantId, RatingEntry::currentRank));
    return competitors.stream()
        .map(participant -> currentRankById.get(participant.participantId()))
        .filter(Objects::nonNull)
        .sorted(Comparator.reverseOrder())
        .toList();
  }

  private int topCount(int competitorsCount) {
    int byShare = BigDecimal.valueOf(competitorsCount).multiply(topShare)
        .setScale(0, RoundingMode.DOWN).intValue();
    return Math.min(maxTopCount, Math.max(1, byShare));
  }

  private static BigDecimal averageOf(List<BigDecimal> values) {
    BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    return sum.divide(BigDecimal.valueOf(values.size()), MathContext.DECIMAL64);
  }
}
