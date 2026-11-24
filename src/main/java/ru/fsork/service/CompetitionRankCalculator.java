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
  // Доля участников группы, по которой берётся ТР для Rсор: 1/3, округление вниз, но не меньше одного.
  private static final int TOP_SHARE_DIVISOR = 3;

  private final Map<String, BigDecimal> ageGroupRankTable = RatingConfig.ageGroupRank();

  /**
   * Рассчитывает Rсор как средний ТР лучших участников группы × (1 + коэффициент статуса),
   * округляя результат до двух знаков. Коэффициент статуса берётся из уровня соревнования (раздел 4.2 README).
   * Если рассчитать невозможно (нет участников с ТР) или группа Ж21А, которую по ТР не рассчитываем,
   * возвращается значение из таблицы «Ранг возрастной группы».
   *
   * @param groupResults     результаты возрастной группы
   * @param ratingSheet      лист текущего ранга с ТР участников
   * @param statusCoefficient коэффициент статуса соревнования, например 0,03
   * @return ранг соревнований для группы
   */
  public GroupComparativeRank calculate(GroupResults groupResults, RatingSheet ratingSheet,
      BigDecimal statusCoefficient) {
    Objects.requireNonNull(groupResults, "Результаты группы не указаны");
    Objects.requireNonNull(ratingSheet, "Лист ранга не указан");
    Objects.requireNonNull(statusCoefficient, "Коэффициент статуса соревнования не указан");
    AgeGroup group = groupResults.group();
    if (group.isSpecialTwentyOneA()) {
      return fromAgeGroupTable(group);
    }
    List<ParticipantResult> competitors = countedParticipants(groupResults);
    List<BigDecimal> currentRanks = currentRanksOf(competitors, ratingSheet);
    if (currentRanks.isEmpty()) {
      return fromAgeGroupTable(group);
    }
    int topSize = Math.min(topCount(competitors.size()), currentRanks.size());
    BigDecimal rank = averageOf(currentRanks.subList(0, topSize))
        .multiply(BigDecimal.ONE.add(statusCoefficient))
        .setScale(RANK_SCALE, RoundingMode.HALF_UP);
    return new GroupComparativeRank(group, rank);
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

  private static int topCount(int competitorsCount) {
    return Math.max(1, competitorsCount / TOP_SHARE_DIVISOR);
  }

  private static BigDecimal averageOf(List<BigDecimal> values) {
    BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    return sum.divide(BigDecimal.valueOf(values.size()), MathContext.DECIMAL64);
  }

  private GroupComparativeRank fromAgeGroupTable(AgeGroup group) {
    return new GroupComparativeRank(group, ageGroupRankTable.get(group.ageGroupRankKey()));
  }
}
