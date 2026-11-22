package ru.fsork.dto;

/**
 * Зачёт, в рамках которого ведётся текущий ранг. NOT_RATED означает незачётный старт.
 */
public enum RatingSeries {
  FOREST("Лесной"),
  PARK("Парковый"),
  WINTER("Зимний");

  private final String russianName;

  RatingSeries(String russianName) {
    this.russianName = russianName;
  }

  public String russianName() {
    return russianName;
  }
}
