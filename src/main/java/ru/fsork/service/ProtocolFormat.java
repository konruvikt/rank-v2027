package ru.fsork.service;

import ru.fsork.dto.AgeGenderGroup;

/**
 * Формат протокола: правила распознавания таблицы участников и разбора каждой строки.
 * Чтобы поддержать новый тип протокола, нужно реализовать этот интерфейс и зарегистрировать его в
 * {@link ProtocolFormatDetector}.
 */
interface ProtocolFormat {

  /**
   * Строка является заголовком таблицы участников этого формата. По такой строке определяется формат протокола.
   */
  boolean isTableHeader(String line);

  /**
   * Распознаёт строку протокола.
   *
   * @return вид строки; строка, которую формат не знает, возвращается как {@link ProtocolLine.Unrecognized}
   * @throws IllegalArgumentException если строка похожа на заголовок группы или участника, но её данные некорректны
   */
  ProtocolLine parseLine(String line);

  /**
   * Возрастная группа по полу и возрасту: «Ж» и 10 дают W10, «М» и 45 дают M45.
   *
   * @throws IllegalArgumentException если такой группы нет в {@link AgeGenderGroup}
   */
  static AgeGenderGroup ageGroupOf(String gender, int age) {
    return ageGroupOf(gender, String.valueOf(age));
  }

  /**
   * Возрастная группа по полу и метке возраста: «Ж»/«М» и «21А» дают W21A/M21A (особая группа, Cyrillic «А» заменяется на «A»).
   *
   * @throws IllegalArgumentException если такой группы нет в {@link AgeGenderGroup}
   */
  static AgeGenderGroup ageGroupOf(String gender, String ageLabel) {
    String prefix = gender.equals("Ж") ? "W" : "M";
    try {
      return AgeGenderGroup.valueOf(prefix + ageLabel.replace('А', 'A'));
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("неизвестная возрастная группа «" + gender + ageLabel + "»", e);
    }
  }
}
