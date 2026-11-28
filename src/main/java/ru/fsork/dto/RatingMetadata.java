package ru.fsork.dto;

/**
 * Блок листа «Метаданные»: одиночный параметр {@link RatingParameter} или таблица {@link RatingTable}.
 */
public sealed interface RatingMetadata permits RatingParameter, RatingTable {
}
