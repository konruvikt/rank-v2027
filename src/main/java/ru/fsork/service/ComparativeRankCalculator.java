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
public class ComparativeRankCalculator {

  private static final int RANK_SCALE = 2;

  private static final Map<Integer, BigDecimal> AGE_GROUP_RANK_TABLE = Map.ofEntries(
      Map.entry(21, new BigDecimal("100")),
      Map.entry(20, new BigDecimal("90")),
      Map.entry(35, new BigDecimal("90")),
      Map.entry(18, new BigDecimal("80")),
      Map.entry(40, new BigDecimal("80")),
      Map.entry(45, new BigDecimal("75")),
      Map.entry(16, new BigDecimal("70")),
      Map.entry(50, new BigDecimal("70")),
      Map.entry(55, new BigDecimal("65")),
      Map.entry(14, new BigDecimal("60")),
      Map.entry(60, new BigDecimal("60")),
      Map.entry(65, new BigDecimal("55")),
      Map.entry(12, new BigDecimal("50")),
      Map.entry(70, new BigDecimal("50")),
      Map.entry(75, new BigDecimal("45")),
      Map.entry(10, new BigDecimal("40")),
      Map.entry(80, new BigDecimal("40")));

  private final BigDecimal statusCoefficient = RatingConfig.statusCoefficient();

  /**
   * Рассчитывает Rсор как средний ТР лучших участников группы × (1 + коэффициент статуса),
   * округляя результат до двух знаков. Коэффициент берётся из rating.yml.
   * Если рассчитать невозможно (нет участников с ТР), возвращается значение из таблицы «Ранг возрастной группы».
   *
   * @param groupResults результаты возрастной группы
   * @param ratingSheet  лист текущего рейтинга с ТР участников
   * @return ранг соревнований для группы
   */
  public GroupComparativeRank calculate(GroupResults groupResults, RatingSheet ratingSheet) {
    Objects.requireNonNull(groupResults, "Результаты группы не указаны");
    Objects.requireNonNull(ratingSheet, "Лист рейтинга не указан");
    AgeGroup group = groupResults.group();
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
    if (competitorsCount >= 9) {
      return 7;
    }
    if (competitorsCount >= 7) {
      return 6;
    }
    if (competitorsCount == 6) {
      return 5;
    }
    return competitorsCount;
  }

  private static BigDecimal averageOf(List<BigDecimal> values) {
    BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    return sum.divide(BigDecimal.valueOf(values.size()), MathContext.DECIMAL64);
  }

  private static GroupComparativeRank fromAgeGroupTable(AgeGroup group) {
    return new GroupComparativeRank(group, AGE_GROUP_RANK_TABLE.get(group.age()));
  }
}
