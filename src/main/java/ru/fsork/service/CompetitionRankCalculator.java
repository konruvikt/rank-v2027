package ru.fsork.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import ru.fsork.config.RatingConfig;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.GroupComparativeRank;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.SportRank;

/**
 * Расчёт ранга соревнований Rсор для возрастной группы.
 */
public class CompetitionRankCalculator {

  private final NavigableMap<Integer, Integer> topCountByParticipants = RatingConfig.competitionRankTopCountByParticipants();

  /**
   * Рассчитывает Rсор как базовый ранг × коэффициент статуса. Результат не округляется: он используется в расчёте Ri
   * без промежуточного округления, а до сотых округляются только итоговые значения. Коэффициент статуса берётся из уровня
   * соревнования (раздел 4.2 README) и применяется всегда, в том числе к значению по умолчанию.
   * Если в группе один учитываемый участник, Rсор = его неприведённый ТР (финишировал) или 0 (снят); коэффициент не применяется.
   * Базовый ранг определяется по разделу 4.1 README: средний ТР лучших участников группы; если он меньше ранга
   * возрастной группы по умолчанию, то по среднему баллу разрядов всех участников группы выбирается ранг по умолчанию
   * (сильные гости из других регионов) или расчётный средний ТР (слабая группа).
   * Группа Ж21А/М21А и группа, в которой средний ТР рассчитать нельзя, всегда берут ранг по умолчанию.
   *
   * @param groupResults      результаты возрастной группы
   * @param ratingSheet       лист текущего ранга с ТР участников и их разрядами
   * @param statusCoefficient коэффициент статуса соревнования, например 0,85
   * @return ранг соревнований для группы
   */
  public GroupComparativeRank calculate(GroupResults groupResults, RatingSheet ratingSheet,
      BigDecimal statusCoefficient) {
    Objects.requireNonNull(groupResults, "Результаты группы не указаны");
    Objects.requireNonNull(ratingSheet, "Лист ранга не указан");
    Objects.requireNonNull(statusCoefficient, "Коэффициент статуса соревнования не указан");
    AgeGenderGroup group = groupResults.group();
    List<ParticipantResult> competitors = countedParticipants(groupResults);
    if (competitors.size() == 1) {
      return new GroupComparativeRank(group, singleParticipantRank(competitors.get(0), group, ratingSheet));
    }
    BigDecimal baseRank = group.isSpecialTwentyOneA()
        ? group.ageGroup().defaultRank()
        : baseRankOf(groupResults, ratingSheet);
    BigDecimal rank = baseRank.multiply(statusCoefficient);
    return new GroupComparativeRank(group, rank);
  }

  /**
   * Единственный учитываемый участник группы: Rсор не считается по среднему. Финишировавший получает свой неприведённый
   * ТР из листа (новичок — ранг по умолчанию возрастной группы), коэффициент статуса не применяется. Снятый получает 0.
   */
  private static BigDecimal singleParticipantRank(ParticipantResult participant, AgeGenderGroup group,
      RatingSheet ratingSheet) {
    if (participant.status() == ParticipantStatus.DNF) {
      return new BigDecimal("0.00");
    }
    return ratingSheet.entries().stream()
        .filter(entry -> entry.participantId().equals(participant.participantId()))
        .findFirst()
        .map(RatingEntry::rawCurrentRank)
        .orElse(group.ageGroup().defaultRank().setScale(2));
  }

  private BigDecimal baseRankOf(GroupResults groupResults, RatingSheet ratingSheet) {
    AgeGroup ageGroup = groupResults.group().ageGroup();
    BigDecimal defaultRank = ageGroup.defaultRank();
    Map<String, RatingEntry> entryById = entryById(ratingSheet);
    List<ParticipantResult> competitors = countedParticipants(groupResults);
    List<BigDecimal> currentRanks = currentRanksOf(competitors, entryById);
    if (currentRanks.isEmpty()) {
      return defaultRank;
    }
    int topCount = topCount(competitors.size());
    BigDecimal calculatedRank = averageOf(currentRanks.subList(0, Math.min(topCount, currentRanks.size())));
    if (calculatedRank.compareTo(defaultRank) >= 0) {
      return calculatedRank;
    }
    BigDecimal sportRankAverage = sportRankAverageOf(competitors, entryById);
    return sportRankAverage.compareTo(BigDecimal.valueOf(ageGroup.sportRankAverageThreshold())) >= 0
        ? defaultRank
        : calculatedRank;
  }

  /**
   * Участники, учитываемые при подсчёте: все, кроме не стартовавших. Снятые учитываются.
   */
  private static List<ParticipantResult> countedParticipants(GroupResults groupResults) {
    return groupResults.participants().stream()
        .filter(participant -> participant.status() != ParticipantStatus.DID_NOT_START)
        .toList();
  }

  private static Map<String, RatingEntry> entryById(RatingSheet ratingSheet) {
    return ratingSheet.entries().stream()
        .collect(Collectors.toMap(RatingEntry::participantId, Function.identity()));
  }

  /**
   * ТР учитываемых участников по убыванию.
   */
  private static List<BigDecimal> currentRanksOf(List<ParticipantResult> competitors,
      Map<String, RatingEntry> entryById) {
    return competitors.stream()
        .map(participant -> entryById.get(participant.participantId()))
        .filter(Objects::nonNull)
        .map(RatingEntry::currentRank)
        .filter(Objects::nonNull)
        .sorted(Comparator.reverseOrder())
        .toList();
  }

  /**
   * Средний балл разрядов всех учитываемых участников группы (финишировавших и снятых): сумма баллов делится на
   * количество участников. Участники без разряда дают 0 баллов. Разряд из протокола имеет приоритет, иначе берётся
   * разряд из листа ранга.
   */
  private static BigDecimal sportRankAverageOf(List<ParticipantResult> competitors, Map<String, RatingEntry> entryById) {
    int sum = competitors.stream()
        .map(participant -> sportRankOf(participant, entryById))
        .filter(Objects::nonNull)
        .mapToInt(SportRank::points)
        .sum();
    return BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(competitors.size()), MathContext.DECIMAL64);
  }

  private static SportRank sportRankOf(ParticipantResult participant, Map<String, RatingEntry> entryById) {
    if (participant.sportRank() != null) {
      return participant.sportRank();
    }
    RatingEntry entry = entryById.get(participant.participantId());
    return entry == null ? null : entry.sportRank();
  }

  /**
   * Количество лучших по ТР: по таблице rating.competition-rank.top-count-by-participants берётся строка с наибольшим
   * числом участников, не превышающим N. Для одного участника, которому строки таблицы не подходят, берётся 1.
   */
  private int topCount(int competitorsCount) {
    Map.Entry<Integer, Integer> rule = topCountByParticipants.floorEntry(competitorsCount);
    return rule == null ? 1 : rule.getValue();
  }

  private static BigDecimal averageOf(List<BigDecimal> values) {
    BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    return sum.divide(BigDecimal.valueOf(values.size()), MathContext.DECIMAL64);
  }
}
