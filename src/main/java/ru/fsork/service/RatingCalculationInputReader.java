package ru.fsork.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import ru.fsork.dto.CalculationMode;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.RatingCalculationParams;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.SeasonStart;
import ru.fsork.dto.StartSettings;
import ru.fsork.dto.StartType;
import ru.fsork.dto.YearSequenceParams;

/**
 * Запрашивает у пользователя параметры расчёта ранга в консоли.
 * Режим, уровень, зачёт и тип старта выбираются номером из списка, пути и год вводятся текстом.
 */
public class RatingCalculationInputReader {

  private static final String QUOTE = "\"";
  private static final int TOTAL_STEPS = 5;
  private static final int YEAR_SEQUENCE_STEPS = 3;

  private final BufferedReader in;
  private final PrintStream out;

  public RatingCalculationInputReader(BufferedReader in, PrintStream out) {
    this.in = Objects.requireNonNull(in, "Поток ввода не указан");
    this.out = Objects.requireNonNull(out, "Поток вывода не указан");
  }

  public CalculationMode readMode() {
    return choose("Режим расчёта", List.of(CalculationMode.values()), CalculationMode::russianName);
  }

  public RatingCalculationParams read() {
    out.println("Введите необходимые для расчёта данные");
    CompetitionLevel level = choose("Шаг 1/" + TOTAL_STEPS + ". Уровень соревнования",
        List.of(CompetitionLevel.values()), CompetitionLevel::russianName);
    RatingSeries series = choose("Шаг 2/" + TOTAL_STEPS + ". Зачёт", List.of(RatingSeries.values()),
        RatingSeries::russianName);
    StartType startType = choose("Шаг 3/" + TOTAL_STEPS + ". Тип старта", List.of(StartType.values()),
        RatingCalculationInputReader::startTypeName);
    String protocolPath = protocolPath();
    Path previousRatingFile = previousRatingFile("Шаг 5/" + TOTAL_STEPS);
    return new RatingCalculationParams(level, series, startType, protocolPath, previousRatingFile);
  }

  public YearSequenceParams readYearSequence() {
    out.println("Введите данные для последовательного расчёта за год");
    int year = year("Шаг 1/" + YEAR_SEQUENCE_STEPS);
    RatingSeries series = choose("Шаг 2/" + YEAR_SEQUENCE_STEPS + ". Зачёт", List.of(RatingSeries.values()),
        RatingSeries::russianName);
    Path previousRatingFile = previousRatingFile("Шаг 3/" + YEAR_SEQUENCE_STEPS);
    return new YearSequenceParams(year, series, previousRatingFile);
  }

  public StartSettings readStartSettings(SeasonStart start) {
    out.println("Старт «" + start.folderName() + "»");
    CompetitionLevel level = choose("Уровень соревнования", List.of(CompetitionLevel.values()),
        CompetitionLevel::russianName);
    StartType startType = choose("Тип старта", List.of(StartType.values()),
        RatingCalculationInputReader::startTypeName);
    return new StartSettings(level, startType);
  }

  private <T> T choose(String title, List<T> options, Function<T, String> label) {
    out.println(title + ":");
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

  private int year(String step) {
    while (true) {
      String text = ask(step + ". Год соревнований (например 2026)");
      if (text.matches("\\d{4}")) {
        return Integer.parseInt(text);
      }
      out.println("Нужно ввести год из четырёх цифр");
    }
  }

  private Path previousRatingFile(String step) {
    String previousPath = unquote(ask(step + ". Путь к предыдущему рангу относительно папки "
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
