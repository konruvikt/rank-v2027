package ru.fsork.dto;

import java.util.List;
import java.util.Objects;

/**
 * Лист текущего рейтинга по одному зачёту.
 */
public record RatingSheet(RatingSeries series, List<RatingEntry> entries) {

  public RatingSheet {
    Objects.requireNonNull(series, "Зачёт листа рейтинга не указан");
    Objects.requireNonNull(entries, "Записи листа рейтинга не указаны");
    entries = List.copyOf(entries);
  }
}
