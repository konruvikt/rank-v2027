package ru.fsork.dto;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Рейтинг одного зачёта: лист мужчин и лист женщин. Оба листа относятся к одному зачёту,
 * и каждый содержит участников только своего пола.
 */
public record RatingSheets(RatingSheet male, RatingSheet female) {

  public RatingSheets {
    Objects.requireNonNull(male, "Лист мужчин не указан");
    Objects.requireNonNull(female, "Лист женщин не указан");
    if (male.gender() != Gender.MALE || female.gender() != Gender.FEMALE) {
      throw new IllegalArgumentException(
          "Листы рейтинга должны соответствовать полу: мужской лист — MALE, женский — FEMALE");
    }
    if (male.series() != female.series()) {
      throw new IllegalArgumentException("Листы мужчин и женщин относятся к разным зачётам");
    }
  }

  /**
   * Создаёт рейтинг зачёта, раскладывая записи по полу. Порядок записей внутри каждого пола сохраняется.
   * Если участников какого-либо пола нет, соответствующий лист пуст.
   */
  public static RatingSheets of(RatingSeries series, List<RatingEntry> entries) {
    Objects.requireNonNull(entries, "Записи листа рейтинга не указаны");
    return new RatingSheets(
        new RatingSheet(series, Gender.MALE, entriesOf(entries, Gender.MALE)),
        new RatingSheet(series, Gender.FEMALE, entriesOf(entries, Gender.FEMALE)));
  }

  public RatingSheet sheetOf(Gender gender) {
    return switch (gender) {
      case MALE -> male;
      case FEMALE -> female;
    };
  }

  public RatingSeries series() {
    return male.series();
  }

  /**
   * Записи обоих листов: сначала мужские, затем женские.
   */
  public List<RatingEntry> entries() {
    return Stream.concat(male.entries().stream(), female.entries().stream()).toList();
  }

  private static List<RatingEntry> entriesOf(List<RatingEntry> entries, Gender gender) {
    return entries.stream()
        .filter(entry -> entry.group().gender() == gender)
        .toList();
  }
}
