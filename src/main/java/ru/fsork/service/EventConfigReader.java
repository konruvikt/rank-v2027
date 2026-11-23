package ru.fsork.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.EventConfig;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.StartType;

/**
 * Чтение параметров старта из файла {@value #FILE_NAME} в папке соревнования.
 * Строки имеют вид {@code ключ=значение}; пустые строки и строки, начинающиеся с {@code #}, пропускаются.
 */
public class EventConfigReader {

  static final String FILE_NAME = "event_config.txt";
  private static final String SERIES_KEY = "series";
  private static final String LEVEL_KEY = "level";
  private static final String START_TYPE_KEY = "startType";

  public EventConfig read(Path eventFolder) {
    Objects.requireNonNull(eventFolder, "Папка соревнования не указана");
    Path file = eventFolder.resolve(FILE_NAME);
    if (!Files.isRegularFile(file)) {
      throw new IllegalArgumentException("В папке соревнования нет файла «" + FILE_NAME + "»: " + eventFolder);
    }
    Map<String, String> values = valuesOf(file);
    return new EventConfig(
        enumValue(values, SERIES_KEY, RatingSeries.class),
        enumValue(values, LEVEL_KEY, CompetitionLevel.class),
        enumValue(values, START_TYPE_KEY, StartType.class));
  }

  private static Map<String, String> valuesOf(Path file) {
    Map<String, String> values = new HashMap<>();
    for (String line : linesOf(file)) {
      String trimmed = line.trim();
      if (trimmed.isEmpty() || trimmed.startsWith("#")) {
        continue;
      }
      int separator = trimmed.indexOf('=');
      if (separator < 0) {
        throw new IllegalArgumentException("Строка «" + trimmed + "» в файле «" + FILE_NAME
            + "» должна иметь вид ключ=значение");
      }
      values.put(trimmed.substring(0, separator).trim(), trimmed.substring(separator + 1).trim());
    }
    return values;
  }

  private static List<String> linesOf(Path file) {
    try {
      return Files.readAllLines(file, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось прочитать файл «" + file + "»", e);
    }
  }

  private static <E extends Enum<E>> E enumValue(Map<String, String> values, String key, Class<E> type) {
    String text = values.get(key);
    if (text == null) {
      throw new IllegalArgumentException("В файле «" + FILE_NAME + "» не задан параметр «" + key + "»");
    }
    return Arrays.stream(type.getEnumConstants())
        .filter(constant -> constant.name().equals(text))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Неизвестное значение «" + text + "» параметра «" + key
            + "» в файле «" + FILE_NAME + "». Допустимые значения: " + allowedValues(type)));
  }

  private static <E extends Enum<E>> String allowedValues(Class<E> type) {
    return Arrays.stream(type.getEnumConstants())
        .map(Enum::name)
        .collect(Collectors.joining(", "));
  }
}
