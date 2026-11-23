package ru.fsork.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import ru.fsork.dto.RatingEntry;

/**
 * Нормировка текущего ранга (ТР) одного листа ранга: ТР лидера становится ровно 100 баллов,
 * остальные участники масштабируются пропорционально: ТР_нов = ТР × 100 / ТР_лидера.
 * Нормировка не меняет Ri, поэтому кэш для следующих стартов остаётся исходным.
 */
public class RatingNormalizer {

  private static final BigDecimal LEADER_RANK = new BigDecimal("100");
  private static final int RANK_SCALE = 2;

  /**
   * Нормирует ТР участников листа. Если лидер имеет ТР 0, масштабировать нельзя, и значения остаются без изменений.
   *
   * @param entries участники одного листа ранга (одного пола)
   * @return участники с нормированным ТР в том же порядке
   */
  public List<RatingEntry> normalize(List<RatingEntry> entries) {
    BigDecimal leader = entries.stream()
        .map(RatingEntry::currentRank)
        .max(Comparator.naturalOrder())
        .orElse(BigDecimal.ZERO);
    if (leader.signum() == 0) {
      return entries;
    }
    return entries.stream()
        .map(entry -> entry.withCurrentRank(scaled(entry.currentRank(), leader)))
        .toList();
  }

  private static BigDecimal scaled(BigDecimal rank, BigDecimal leader) {
    return rank.multiply(LEADER_RANK).divide(leader, RANK_SCALE, RoundingMode.HALF_UP);
  }
}
