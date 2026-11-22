package ru.fsork.dto;

/**
 * Режим работы программы: расчёт одного старта или последовательный расчёт всех стартов года.
 */
public enum CalculationMode {
  SINGLE_START("Один старт"),
  YEAR_SEQUENCE("Последовательно все старты года");

  private final String russianName;

  CalculationMode(String russianName) {
    this.russianName = russianName;
  }

  public String russianName() {
    return russianName;
  }
}
