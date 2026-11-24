package ru.fsork.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheet;

/**
 * Расчёт ранга соревнования участника Ri для участников, имеющих результат на старте.
 */
public class ParticipantRankCalculator {

  private static final int RANK_SCALE = 2;
  // Доля участников группы, по которой берётся t_сравнит: 2/3, округление вниз, но не меньше одного.
  private static final int COMPARATIVE_TIME_SHARE_NUMERATOR = 2;
  private static final int COMPARATIVE_TIME_SHARE_DENOMINATOR = 3;

  private final CompetitionRankCalculator competitionRankCalculator = new CompetitionRankCalculator();

  /**
   * Рассчитывает Ri = (t_сравнит / t_участника) × Rсор × (1 − k × ((S − 1) / (N − 1))).
   * Ri считается только для участников с результатом (финишировавших); не стартовавшие и снятые Ri не получают.
   * t_сравнит — среднее время лучших участников группы, количество которых определяется по числу финишировавших.
   * N — число финишировавших; если финишировал один участник, принимается N = 2.
   *
   * @param groupResults результаты возрастной группы
   * @param ratingSheet  лист текущего ранга с ТР участников (для расчёта Rсор)
   * @param k                коэффициент типа старта: 0,15 при раздельном старте, 0,30 при общем
   * @param statusCoefficient коэффициент статуса соревнования (уровень старта, раздел 4.2 README)
   * @return ранги Ri участников с результатом, в порядке протокола; значение Ri хранится в поле currentRank
   */
  public List<RatingEntry> calculate(GroupResults groupResults, RatingSheet ratingSheet, BigDecimal k,
      BigDecimal statusCoefficient) {
    Objects.requireNonNull(groupResults, "Результаты группы не указаны");
    Objects.requireNonNull(ratingSheet, "Лист ранга не указан");
    Objects.requireNonNull(k, "Коэффициент типа старта не указан");
    Objects.requireNonNull(statusCoefficient, "Коэффициент статуса соревнования не указан");
    if (k.signum() < 0 || k.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException("Коэффициент типа старта должен быть от 0 до 1 включительно");
    }
    List<ParticipantResult> finishers = finishersOf(groupResults);
    if (finishers.isEmpty()) {
      return List.of();
    }
    AgeGroup group = groupResults.group();
    BigDecimal comparativeRank = competitionRankCalculator.calculate(groupResults, ratingSheet, statusCoefficient)
        .comparativeRank();
    BigDecimal comparativeTime = averageTimeOfBest(finishers);
    BigDecimal competitorsDivisor = BigDecimal.valueOf(Math.max(finishers.size(), 2) - 1);
    return finishers.stream()
        .map(participant -> new RatingEntry(
            participant.participantId(),
            participant.firstName(),
            participant.lastName(),
            participant.birthYear(),
            participant.team(),
            group,
            rankOf(participant, comparativeTime, comparativeRank, k, competitorsDivisor)))
        .toList();
  }

  /**
   * Участники, имеющие результат: финишировавшие. Не стартовавшие и снятые исключаются.
   */
  private static List<ParticipantResult> finishersOf(GroupResults groupResults) {
    return groupResults.participants().stream()
        .filter(ParticipantResult::hasResult)
        .toList();
  }

  /**
   * Среднее время в секундах лучших участников группы.
   */
  private BigDecimal averageTimeOfBest(List<ParticipantResult> finishers) {
    int bestCount = bestCount(finishers.size());
    BigDecimal sum = finishers.stream()
        .map(ParticipantResult::time)
        .sorted()
        .limit(bestCount)
        .map(time -> BigDecimal.valueOf(time.getSeconds()))
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    return sum.divide(BigDecimal.valueOf(bestCount), MathContext.DECIMAL64);
  }

  private static int bestCount(int finishersCount) {
    return Math.max(1, finishersCount * COMPARATIVE_TIME_SHARE_NUMERATOR / COMPARATIVE_TIME_SHARE_DENOMINATOR);
  }

  private static BigDecimal rankOf(
      ParticipantResult participant,
      BigDecimal comparativeTime,
      BigDecimal comparativeRank,
      BigDecimal k,
      BigDecimal competitorsDivisor) {
    BigDecimal participantTime = BigDecimal.valueOf(participant.time().getSeconds());
    BigDecimal placePenalty = k.multiply(BigDecimal.valueOf(participant.place() - 1L))
        .divide(competitorsDivisor, MathContext.DECIMAL64);
    return comparativeTime.divide(participantTime, MathContext.DECIMAL64)
        .multiply(comparativeRank)
        .multiply(BigDecimal.ONE.subtract(placePenalty))
        .setScale(RANK_SCALE, RoundingMode.HALF_UP);
  }
}
