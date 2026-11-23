package ru.fsork.dto;

import java.util.Objects;

/**
 * Параметры старта из файла event_config.txt: зачёт, уровень соревнования и тип старта.
 *
 * @param series    зачёт, по которому ведётся ранг
 * @param level     уровень (статус) соревнования
 * @param startType тип старта: раздельный или общий
 */
public record EventConfig(RatingSeries series, CompetitionLevel level, StartType startType) {

  public EventConfig {
    Objects.requireNonNull(series, "Зачёт не указан в конфигурации старта");
    Objects.requireNonNull(level, "Уровень соревнования не указан в конфигурации старта");
    Objects.requireNonNull(startType, "Тип старта не указан в конфигурации старта");
  }
}
