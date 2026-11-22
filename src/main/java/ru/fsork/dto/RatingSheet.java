package ru.fsork.dto;

import java.util.List;
import java.util.Objects;

/**
 * Лист текущего ранга одного пола по одному зачёту. Все участники листа принадлежат полу {@code gender}.
 */
public record RatingSheet(RatingSeries series, Gender gender, List<RatingEntry> entries) {

  public RatingSheet {
    Objects.requireNonNull(series, "Зачёт листа ранга не указан");
    Objects.requireNonNull(gender, "Пол листа ранга не указан");
    Objects.requireNonNull(entries, "Записи листа ранга не указаны");
    entries.stream()
        .filter(entry -> entry.group().gender() != gender)
        .findFirst()
        .ifPresent(entry -> {
          throw new IllegalArgumentException("Участник «" + entry.lastName() + " " + entry.firstName()
              + "» из группы " + entry.group().name() + " не относится к листу ранга " + genderLabel(gender));
        });
    entries = List.copyOf(entries);
  }

  private static String genderLabel(Gender gender) {
    return switch (gender) {
      case MALE -> "мужчин";
      case FEMALE -> "женщин";
    };
  }
}
