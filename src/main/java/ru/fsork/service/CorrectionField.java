package ru.fsork.service;

import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;

/**
 * Поля участника, которые можно исправить файлом {@code corrections.txt}.
 * Группа в этот список не входит: она нужна только для поиска участника и не изменяется.
 */
enum CorrectionField {
  LAST_NAME("Фамилия"),
  FIRST_NAME("Имя"),
  BIRTH_YEAR("Год рождения"),
  TEAM("Команда"),
  SPORT_RANK("Разряд"),
  RESULT("Результат"),
  PLACE("Место");

  private final String title;

  CorrectionField(String title) {
    this.title = title;
  }

  /**
   * @return название поля, как оно записывается в файле исправлений
   */
  String title() {
    return title;
  }

  /**
   * @param text название поля из файла, без учёта регистра и пробелов по краям
   * @return поле или пусто, если такого поля нет
   */
  static Optional<CorrectionField> ofTitle(String text) {
    String normalized = text.strip();
    return Arrays.stream(values())
        .filter(field -> field.title.equalsIgnoreCase(normalized))
        .findFirst();
  }

  /**
   * @return все названия полей через запятую, для сообщений об ошибках
   */
  static String titles() {
    return Arrays.stream(values())
        .map(CorrectionField::title)
        .collect(Collectors.joining(", "));
  }

  /**
   * Текущее значение поля в том виде, в каком оно записывается в файл исправлений.
   * Пустое значение (нет команды, разряда, места) возвращается как пустая строка.
   */
  String currentValue(ParticipantResult participant) {
    return switch (this) {
      case LAST_NAME -> participant.lastName();
      case FIRST_NAME -> participant.firstName();
      case BIRTH_YEAR -> participant.birthYear() == null ? "" : String.valueOf(participant.birthYear());
      case TEAM -> participant.team();
      case SPORT_RANK -> participant.sportRank() == null ? "" : participant.sportRank().label();
      case RESULT -> resultText(participant);
      case PLACE -> participant.place() == null ? "" : String.valueOf(participant.place());
    };
  }

  private static String resultText(ParticipantResult participant) {
    if (participant.status() == ParticipantStatus.DID_NOT_START) {
      return "н/с";
    }
    if (participant.status() == ParticipantStatus.DNF) {
      return "снят";
    }
    return timeText(participant.time());
  }

  private static String timeText(Duration time) {
    long seconds = time.getSeconds();
    return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds % 3600 / 60, seconds % 60);
  }
}
