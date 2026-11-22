package ru.fsork.dto;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Параметры последовательного расчёта за год. Предыдущий ранг может быть {@code null}, если первый старт года
 * рассчитывается как первый ранг зачёта. Путь задан относительно каталога ресурсов.
 */
public record YearSequenceParams(int year, RatingSeries series, Path previousRatingFile) {

  public YearSequenceParams {
    Objects.requireNonNull(series, "Зачёт не указан");
  }
}
