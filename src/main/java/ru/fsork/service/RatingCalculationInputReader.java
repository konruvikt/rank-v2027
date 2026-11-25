package ru.fsork.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import ru.fsork.dto.CalculationMode;

/**
 * Запрашивает у пользователя в консоли режим расчёта и путь к папке соревнования или папке года.
 * Параметры старта (зачёт, уровень, тип) читаются из файла event_config.txt в папке соревнования.
 */
public class RatingCalculationInputReader {

  private static final String QUOTE = "\"";
  private static final Path RESOURCES_ROOT = Path.of("src", "main", "resources");

  private final BufferedReader in;
  private final PrintStream out;

  public RatingCalculationInputReader(BufferedReader in, PrintStream out) {
    this.in = Objects.requireNonNull(in, "Поток ввода не указан");
    this.out = Objects.requireNonNull(out, "Поток вывода не указан");
  }

  public CalculationMode readMode() {
    out.println("Режим расчёта:");
    List<CalculationMode> modes = List.of(CalculationMode.values());
    for (int index = 0; index < modes.size(); index++) {
      out.println("  " + (index + 1) + ". " + modes.get(index).russianName());
    }
    while (true) {
      Integer number = numberOf(ask("Введите номер"));
      if (number != null && number >= 1 && number <= modes.size()) {
        return modes.get(number - 1);
      }
      out.println("Нужно ввести номер от 1 до " + modes.size());
    }
  }

  public Path readEventFolder() {
    return requiredPath("Путь к папке соревнования (например FOREST\\2026\\20260920_ПСШ_2_кросс-классика)",
        "Путь к папке соревнования не может быть пустым");
  }

  public Path readYearFolder() {
    return requiredPath("Путь к папке года (например FOREST\\2026)", "Путь к папке года не может быть пустым");
  }

  private Path requiredPath(String prompt, String emptyMessage) {
    while (true) {
      String path = unquote(ask(prompt));
      if (!path.isEmpty()) {
        return resolveInResources(Path.of(path));
      }
      out.println(emptyMessage);
    }
  }

  // Данные протоколов лежат в src\main\resources, поэтому относительный путь, которого нет от корня проекта,
  // ищется там. Абсолютный путь и путь, существующий от корня проекта, не меняются.
  private static Path resolveInResources(Path path) {
    if (path.isAbsolute() || Files.exists(path)) {
      return path;
    }
    return RESOURCES_ROOT.resolve(path);
  }


  private String ask(String prompt) {
    out.print(prompt + ": ");
    out.flush();
    String line;
    try {
      line = in.readLine();
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось прочитать ввод с консоли", e);
    }
    if (line == null) {
      throw new IllegalStateException("Ввод прерван: не все данные для расчёта введены");
    }
    return line.trim();
  }

  private static Integer numberOf(String text) {
    try {
      return Integer.valueOf(text);
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static String unquote(String text) {
    if (text.length() >= 2 && text.startsWith(QUOTE) && text.endsWith(QUOTE)) {
      return text.substring(1, text.length() - 1).trim();
    }
    return text;
  }
}
