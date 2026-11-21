package ru.fsork.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import ru.fsork.config.RatingConfig;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheet;

/**
 * Расчёт текущего ранга (ТР) участника при пропуске или снятии зачётного старта.
 */
public class SkipOrDnfPenaltyCalculator {

  private static final int RANK_SCALE = 2;

  private final BigDecimal penalty = RatingConfig.skipOrDnfPenalty();

  /**
   * Рассчитывает новый ТР участника: ТР_нов = ТР_стар × (1 − β), где β берётся из rating.yml.
   *
   * @param participantId идентификатор участника, пропустившего или снявшегося со старта
   * @param ratingSheet   лист текущего рейтинга с ТР участников
   * @return новый ТР участника, округлённый до двух знаков
   * @throws IllegalArgumentException если участника нет в листе рейтинга
   */
  public BigDecimal calculate(String participantId, RatingSheet ratingSheet) {
    Objects.requireNonNull(participantId, "Идентификатор участника не указан");
    Objects.requireNonNull(ratingSheet, "Лист рейтинга не указан");
    BigDecimal currentRank = currentRankOf(participantId, ratingSheet);
    return currentRank.multiply(BigDecimal.ONE.subtract(penalty))
        .setScale(RANK_SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal currentRankOf(String participantId, RatingSheet ratingSheet) {
    return ratingSheet.entries().stream()
        .filter(entry -> entry.participantId().equals(participantId))
        .findFirst()
        .map(RatingEntry::currentRank)
        .orElseThrow(() -> new IllegalArgumentException(
            "Участник с идентификатором «" + participantId + "» не найден в листе рейтинга"));
  }
}
