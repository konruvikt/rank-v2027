package ru.fsork.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingEntry;

/**
 * Нормализация текущего ранга (ТР): у лидера каждого рейтинга ровно 100 баллов.
 */
public class RatingNormalizer {

  private static final BigDecimal LEADER_RANK = new BigDecimal("100");
  private static final int RANK_SCALE = 2;

  /**
   * Пропорционально масштабирует ТР участников так, чтобы лидер мужского и лидер женского рейтинга имели по 100 баллов.
   * ТР_нов = ТР × 100 / ТР_лидера, округление до двух знаков. Мужской и женский рейтинги нормализуются отдельно.
   * Если у всех участников пола ТР равен 0, масштабирование для него не выполняется.
   *
   * @param entries записи рейтинга обоих полов
   * @return записи с нормализованным ТР в том же порядке
   */
  public List<RatingEntry> normalize(List<RatingEntry> entries) {
    Objects.requireNonNull(entries, "Записи рейтинга не указаны");
    Map<Gender, BigDecimal> leaderRanks = entries.stream()
        .collect(Collectors.toMap(
            entry -> entry.group().gender(),
            RatingEntry::currentRank,
            BigDecimal::max));
    return entries.stream()
        .map(entry -> rescale(entry, leaderRanks.get(entry.group().gender())))
        .toList();
  }

  private static RatingEntry rescale(RatingEntry entry, BigDecimal leaderRank) {
    if (leaderRank.signum() == 0) {
      return entry;
    }
    BigDecimal rank = entry.currentRank()
        .multiply(LEADER_RANK)
        .divide(leaderRank, RANK_SCALE, RoundingMode.HALF_UP);
    return entry.withCurrentRank(rank);
  }
}
