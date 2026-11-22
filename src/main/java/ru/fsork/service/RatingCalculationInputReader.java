package ru.fsork.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.RatingCalculationParams;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.StartType;

/**
 * Запрашивает у пользователя параметры расчёта ранга в консоли.
 * Уровень, зачёт и тип старта выбираются номером из списка, пути вводятся текстом.
 */
public class RatingCalculationInputReader {

  private static final String QUOTE = "\"";
  private static final int TOTAL_STEPS = 5;

  private final BufferedReader in;
  private final PrintStream out;

  public RatingCalculationInputReader(BufferedReader in, PrintStream out) {
    this.in = Objects.requireNonNull(in, "Поток ввода не указан");
    this.out = Objects.requireNonNull(out, "Поток вывода не указан");
  }

  public RatingCalculationParams read() {
    out.println("Введите необходимые для расчёта данные");
    CompetitionLevel level = choose(1, "Уровень соревнования", List.of(CompetitionLevel.values()),
        CompetitionLevel::russianName);
    RatingSeries series = choose(2, "Зачёт", List.of(RatingSeries.values()), RatingSeries::russianName);
    StartType startType = choose(3, "Тип старта", List.of(StartType.values()),
        RatingCalculationInputReader::startTypeName);
    String protocolPath = protocolPath();
    Path previousRatingFile = previousRatingFile();
    return new RatingCalculationParams(level, series, startType, protocolPath, previousRatingFile);
  }

  private <T> T choose(int step, String title, List<T> options, Function<T, String> label) {
    out.println("Шаг " + step + "/" + TOTAL_STEPS + ". " + title + ":");
    for (int index = 0; index < options.size(); index++) {
      out.println("  " + (index + 1) + ". " + label.apply(options.get(index)));
    }
    while (true) {
      Integer number = numberOf(ask("Введите номер"));
      if (number != null && number >= 1 && number <= options.size()) {
        return options.get(number - 1);
      }
      out.println("Нужно ввести номер от 1 до " + options.size());
    }
  }

  // Путь в ресурсах использует «/», а при копировании из Проводника Windows приходит с «\».
  private String protocolPath() {
    while (true) {
      String path = unquote(ask("Шаг 4/" + TOTAL_STEPS + ". Путь к протоколу относительно папки src\\main\\resources "
          + "(например FOREST\\2026\\20260502_Онежская_весна_классика\\20260502 Онежская весна классика.pdf)"));
      if (!path.isEmpty()) {
        return path.replace('\\', '/');
      }
      out.println("Путь к протоколу не может быть пустым");
    }
  }

  private Path previousRatingFile() {
    String previousPath = unquote(ask("Шаг 5/" + TOTAL_STEPS + ". Путь к предыдущему рангу относительно папки "
        + "src\\main\\resources или полный путь (Enter — первый ранг)"));
    return previousPath.isEmpty() ? null : Path.of(previousPath);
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

  private static String startTypeName(StartType startType) {
    return switch (startType) {
      case SEPARATE -> "Раздельный";
      case MASS -> "Общий";
    };
  }
}
