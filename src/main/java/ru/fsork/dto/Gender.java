package ru.fsork.dto;

/**
 * Пол участника. Определяет префикс возрастной группы: М — мужчины, Ж — женщины.
 */
public enum Gender {
  MALE("М"),
  FEMALE("Ж");

  private final String label;

  Gender(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
