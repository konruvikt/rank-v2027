package ru.fsork.dto;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Параметры расчёта ранга, введённые пользователем.
 * Путь к протоколу и путь к предыдущему рангу заданы относительно каталога ресурсов. Путь к предыдущему рангу может
 * быть {@code null}, если ранг считается первым.
 */
public record RatingCalculationParams(
    CompetitionLevel level,
    RatingSeries series,
    StartType startType,
    String protocolPath,
    Path previousRatingFile) {

  public RatingCalculationParams {
    Objects.requireNonNull(level, "Уровень соревнования не указан");
    Objects.requireNonNull(series, "Зачёт не указан");
    Objects.requireNonNull(startType, "Тип старта не указан");
    Objects.requireNonNull(protocolPath, "Путь к протоколу не указан");
  }
}
