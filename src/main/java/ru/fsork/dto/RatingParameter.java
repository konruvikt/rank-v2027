package ru.fsork.dto;

/**
 * Общий для всех групп параметр соревнования для листа «Метаданные»: название и значение.
 *
 * @param label название параметра, например «Коэффициент статуса»
 * @param value значение параметра, например «0.85»
 */
public record RatingParameter(String label, String value) implements RatingMetadata {
}
