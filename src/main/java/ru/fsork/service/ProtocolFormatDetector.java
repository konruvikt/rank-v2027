package ru.fsork.service;

import java.util.List;
import java.util.Objects;

/**
 * Определяет формат протокола по его тексту. Форматы проверяются в порядке регистрации,
 * побеждает первый, у которого в тексте есть строка заголовка таблицы.
 */
class ProtocolFormatDetector {

  private final List<ProtocolFormat> formats;

  ProtocolFormatDetector() {
    this(List.of(new BirthYearProtocolFormat(), new BirthDateProtocolFormat()));
  }

  ProtocolFormatDetector(List<ProtocolFormat> formats) {
    this.formats = List.copyOf(Objects.requireNonNull(formats, "Список форматов протокола не указан"));
  }

  /**
   * @param fileName имя файла, нужно только для сообщения об ошибке
   * @param text     текст протокола
   * @return формат, которому соответствует протокол
   * @throws ProtocolException если ни один формат не подошёл
   */
  ProtocolFormat detect(String fileName, String text) {
    return formats.stream()
        .filter(format -> text.lines().map(String::strip).anyMatch(format::isTableHeader))
        .findFirst()
        .orElseThrow(() -> new ProtocolException("Не удалось определить формат протокола «" + fileName
            + "»: в тексте нет заголовка таблицы участников, который поддерживает программа"));
  }
}
