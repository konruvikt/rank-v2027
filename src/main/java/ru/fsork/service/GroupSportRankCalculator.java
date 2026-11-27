package ru.fsork.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;

/**
 * Средний балл разрядов каждой возрастной группы старта (README 4.4): среди финишировавших и снятых участников,
 * участник без разряда даёт 0 баллов, не стартовавшие не учитываются.
 */
public class GroupSportRankCalculator {

  private static final int AVERAGE_SCALE = 2;

  /**
   * @param groups результаты групп протокола
   * @return средний балл разрядов по группам; группы без стартовавших участников в результат не попадают
   */
  public Map<AgeGenderGroup, BigDecimal> averagesOf(List<GroupResults> groups) {
    return groups.stream()
        .filter(group -> startedOf(group).findAny().isPresent())
        .collect(Collectors.toMap(GroupResults::group, this::averageOf));
  }

  private BigDecimal averageOf(GroupResults group) {
    List<ParticipantResult> started = startedOf(group).toList();
    int totalPoints = started.stream()
        .mapToInt(participant -> participant.sportRank() == null ? 0 : participant.sportRank().points())
        .sum();
    return BigDecimal.valueOf(totalPoints)
        .divide(BigDecimal.valueOf(started.size()), AVERAGE_SCALE, RoundingMode.HALF_UP);
  }

  private static Stream<ParticipantResult> startedOf(GroupResults group) {
    return group.participants().stream()
        .filter(participant -> participant.status() != ParticipantStatus.DID_NOT_START);
  }
}
