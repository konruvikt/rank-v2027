package ru.fsork.dto;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Соревнование, из протокола которого извлечены результаты.
 */
public record Competition(
    String name,
    LocalDate date,
    StartType startType,
    RatingSeries series,
    CompetitionLevel level) {

  public Competition {
    Objects.requireNonNull(name, "Название соревнования не указано");
    Objects.requireNonNull(date, "Дата соревнования не указана");
    Objects.requireNonNull(startType, "Тип старта соревнования не указан");
    Objects.requireNonNull(series, "Зачёт соревнования не указан");
    Objects.requireNonNull(level, "Уровень (статус) соревнования не указан");
  }
}
