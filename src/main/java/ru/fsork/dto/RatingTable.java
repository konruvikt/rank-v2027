package ru.fsork.dto;

import java.util.List;
import java.util.Objects;

/**
 * Таблица листа «Метаданные», например уровни соревнований или ранг по числу участников. Заголовка у таблицы нет:
 * первая строка листа — названия столбцов.
 *
 * @param headers названия столбцов
 * @param rows    строки таблицы, каждая строка содержит значения столбцов в порядке {@code headers}
 */
public record RatingTable(List<String> headers, List<List<String>> rows) implements RatingMetadata {

  public RatingTable {
    Objects.requireNonNull(headers, "Названия столбцов таблицы не указаны");
    Objects.requireNonNull(rows, "Строки таблицы не указаны");
    headers = List.copyOf(headers);
    rows = rows.stream().map(List::copyOf).toList();
  }
}
