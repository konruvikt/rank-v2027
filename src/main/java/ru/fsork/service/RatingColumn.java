package ru.fsork.service;

/**
 * Столбцы листа «Мужчины» / «Женщины» Excel-файла ранга в порядке записи: номер, фамилия, имя, год рождения,
 * команда, группа, ранг, предыдущий ранг, изменение ранга, предыдущее место, изменение места, id участника.
 * Порядок столбцов в файле соответствует порядку констант; при чтении столбцы ищутся по заголовку.
 */
enum RatingColumn {
  PLACE("№"),
  LAST_NAME("Фамилия"),
  FIRST_NAME("Имя"),
  BIRTH_YEAR("Год рождения"),
  TEAM("Команда"),
  GROUP("Группа"),
  RANK("Ранг"),
  PREVIOUS_RANK("Пред. ранг"),
  RANK_CHANGE("Изм. ранга"),
  PREVIOUS_PLACE("Пред. место"),
  PLACE_CHANGE("Изм. места"),
  PARTICIPANT_ID("ID участника");

  private final String title;

  RatingColumn(String title) {
    this.title = title;
  }

  String title() {
    return title;
  }
}
