package ru.fsork.dto;

import java.util.Objects;

/**
 * Настройки старта, которые нельзя взять из папки: уровень соревнования и тип старта.
 */
public record StartSettings(CompetitionLevel level, StartType startType) {

  public StartSettings {
    Objects.requireNonNull(level, "Уровень соревнования не указан");
    Objects.requireNonNull(startType, "Тип старта не указан");
  }
}
