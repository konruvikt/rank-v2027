package ru.fsork.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import ru.fsork.config.RatingConfig;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.GroupComparativeRank;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RankCalculationDetails;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheet;

/**
 * Расчёт ранга соревнования участника Ri для участников, имеющих результат на старте.
 * Если в группе стартовал один участник, Ri по формуле не считается (см. {@link #calculate}).
 */
public class ParticipantRankCalculator {

  private static final int RANK_SCALE = 2;

  private final NavigableMap<Integer, Integer> comparativeTimeTopCountByParticipants = RatingConfig.comparativeTimeTopCountByParticipants();

  private final BigDecimal timeRatioMax = RatingConfig.timeRatioMax();

  private final CompetitionRankCalculator competitionRankCalculator = new CompetitionRankCalculator();

  /**
   * Рассчитывает Ri = (t_сравнит / t_участника) × Rсор × (1 − k × ((S − 1) / (N − 1))).
   * Ri считается только для участников с результатом (финишировавших); не стартовавшие и снятые Ri не получают.
   * t_сравнит — среднее время лучших участников группы, количество которых определяется по числу участников с результатом.
   * N — число участников с результатом (без снятых и не стартовавших); если таких один, принимается N = 2.
   * Если в группе стартовал один участник (финишёр или снятый), Ri по формуле не считается:
   * финишёр получает неприведённый ТР из предыдущего листа или ранг по умолчанию, если он новичок; снятый Ri не получает (см. {@link #singleStarterEntries}).
   *
   * @param groupResults результаты возрастной группы
   * @param ratingSheet  лист текущего ранга с ТР участников (для расчёта Rсор и неприведённого ТР)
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
    if (startedCount(groupResults) == 1) {
      return singleStarterEntries(groupResults, ratingSheet);
    }
    List<ParticipantResult> finishers = finishersOf(groupResults);
    if (finishers.isEmpty()) {
      return List.of();
    }
    AgeGenderGroup group = groupResults.group();
    GroupComparativeRank comparative = competitionRankCalculator.calculate(groupResults, ratingSheet, statusCoefficient);
    BigDecimal comparativeTime = averageTimeOfBest(finishers);
    BigDecimal competitorsDivisor = BigDecimal.valueOf(Math.max(finishers.size(), 2) - 1);
    return finishers.stream()
        .map(participant -> {
          BigDecimal timeRatio = cappedTimeRatio(comparativeTime, participantTimeOf(participant));
          BigDecimal placeMultiplier = placeMultiplierOf(participant, k, competitorsDivisor);
          RankCalculationDetails details = new RankCalculationDetails(timeRatio, comparative.comparativeRank(),
              placeMultiplier);
          return new RatingEntry(
              participant.participantId(),
              participant.firstName(),
              participant.lastName(),
              participant.birthYear(),
              participant.team(),
              participant.sportRank(),
              group,
              rankOf(timeRatio, comparative.comparativeRank(), placeMultiplier),
              null,
              List.of(),
              null,
              details);
        })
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
   * Число стартовавших в группе: финишировавшие и снятые (не стартовавшие не считаются).
   */
  private static long startedCount(GroupResults groupResults) {
    return groupResults.participants().stream()
        .filter(participant -> participant.status() != ParticipantStatus.DID_NOT_START)
        .count();
  }

  /**
   * Единственный стартовавший участник группы: Ri по формуле не считается.
   * Финишёр получает неприведённый ТР из предыдущего листа; новичок (его нет в листе) — ранг по умолчанию возрастной группы
   * (README 4, пункт 3). Если в листе есть участник без неприведённого ТР, записи не создаётся.
   * Снятый участник Ri не получает (в ранге Ri = 0).
   */
  private static List<RatingEntry> singleStarterEntries(GroupResults groupResults, RatingSheet ratingSheet) {
    AgeGenderGroup group = groupResults.group();
    return finishersOf(groupResults).stream()
        .flatMap(participant -> singleStarterRankOf(participant, group, ratingSheet).stream()
            .map(rank -> singleStarterEntry(participant, group, rank)))
        .toList();
  }

  private static Optional<BigDecimal> singleStarterRankOf(ParticipantResult participant, AgeGenderGroup group,
      RatingSheet ratingSheet) {
    return ratingSheet.entries().stream()
        .filter(entry -> entry.participantId().equals(participant.participantId()))
        .findFirst()
        .map(entry -> Optional.ofNullable(entry.rawCurrentRank()))
        .orElseGet(() -> Optional.of(group.ageGroup().defaultRank()));
  }

  private static RatingEntry singleStarterEntry(ParticipantResult participant, AgeGenderGroup group,
      BigDecimal rawRank) {
    return new RatingEntry(
        participant.participantId(),
        participant.firstName(),
        participant.lastName(),
        participant.birthYear(),
        participant.team(),
        participant.sportRank(),
        group,
        rawRank.setScale(RANK_SCALE, RoundingMode.HALF_UP),
        null,
        List.of(),
        null,
        null);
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

  /**
   * Количество лучших участников с результатом для t_сравнит по таблице rating.comparative-time.top-count-by-participants.
   */
  private int bestCount(int finishersCount) {
    return TopCountRule.topCount(comparativeTimeTopCountByParticipants, finishersCount);
  }

  /**
   * Первый множитель t_сравнит / t_участника, ограниченный сверху значением rating.time-ratio.max.
   */
  private BigDecimal cappedTimeRatio(BigDecimal comparativeTime, BigDecimal participantTime) {
    BigDecimal ratio = comparativeTime.divide(participantTime, MathContext.DECIMAL64);
    return ratio.min(timeRatioMax);
  }

  /**
   * Третий множитель 1 − k × ((S − 1) / (N − 1)) без округления: при расчёте Ri используется полная точность.
   */
  private static BigDecimal placeMultiplierOf(ParticipantResult participant, BigDecimal k,
      BigDecimal competitorsDivisor) {
    BigDecimal share = k.multiply(BigDecimal.valueOf(participant.place() - 1L))
        .divide(competitorsDivisor, MathContext.DECIMAL64);
    return BigDecimal.ONE.subtract(share);
  }

  private static BigDecimal participantTimeOf(ParticipantResult participant) {
    return BigDecimal.valueOf(participant.time().getSeconds());
  }

  /**
   * Ri = первый множитель × Rсор × третий множитель: множители берутся без округления.
   */
  private static BigDecimal rankOf(BigDecimal timeRatio, BigDecimal comparativeRank, BigDecimal placeMultiplier) {
    return timeRatio
        .multiply(comparativeRank)
        .multiply(placeMultiplier)
        .setScale(RANK_SCALE, RoundingMode.HALF_UP);
  }
}
