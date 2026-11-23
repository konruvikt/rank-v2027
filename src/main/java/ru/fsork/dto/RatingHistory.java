package ru.fsork.dto;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * История стартов зачёта, нужная для расчёта текущего старта.
 *
 * @param starts           ранги предыдущих стартов от старого к новому
 * @param latestRating     ранг, рассчитанный по последнему предыдущему старту;
 *                         пустой, если истории нет
 * @param latestRatingFile файл {@code latestRating}; {@code null}, если истории нет
 * @param startNames       названия папок предыдущих стартов окна от старого к новому (для метаданных)
 */
public record RatingHistory(
    List<RatingSheets> starts,
    RatingSheets latestRating,
    Path latestRatingFile,
    List<String> startNames) {

  public RatingHistory {
    Objects.requireNonNull(starts, "История стартов не указана");
    Objects.requireNonNull(latestRating, "Последний ранг не указан");
    Objects.requireNonNull(startNames, "Названия стартов не указаны");
    starts = List.copyOf(starts);
    startNames = List.copyOf(startNames);
  }

  public RatingHistory(List<RatingSheets> starts, RatingSheets latestRating, Path latestRatingFile) {
    this(starts, latestRating, latestRatingFile, List.of());
  }
}
