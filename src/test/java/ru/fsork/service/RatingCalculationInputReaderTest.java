package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.CalculationMode;

class RatingCalculationInputReaderTest {

  private static final String EVENT_FOLDER = Path.of("FOREST", "2026", "20260502_Онежская_весна_классика").toString();
  private static final String YEAR_FOLDER = Path.of("FOREST", "2026").toString();
  private static final Path RESOURCES = Path.of("src", "main", "resources");

  private final ByteArrayOutputStream output = new ByteArrayOutputStream();

  // Режимы: 1 — один старт, 2 — последовательный расчёт всех стартов года. Номер вне диапазона повторяет запрос.
  @Test
  void calculationModeIsChosenByNumber() {
    assertEquals(CalculationMode.YEAR_SEQUENCE, reader("9", "2").readMode());
    assertEquals(CalculationMode.SINGLE_START, reader("1").readMode());
    assertTrue(output().contains("от 1 до 2"), output());
  }

  // Путь к папке старта вводится текстом; параметры старта читаются из event_config.txt, поэтому здесь их нет.
  // Относительный путь FOREST\2026\... не существует от корня проекта, поэтому он ищется в src\main\resources.
  @Test
  void eventFolderPathIsResolvedInResources() {
    Path folder = reader(EVENT_FOLDER).readEventFolder();

    assertEquals(RESOURCES.resolve(EVENT_FOLDER), folder);
    assertTrue(output().contains("Путь к папке соревнования (например FOREST\\2026\\20260920_ПСШ_2_кросс-классика)"),
        output());
  }

  // Пустой ввод не принимается: запрос повторяется, пока не введён непустой путь.
  @Test
  void blankEventFolderIsAskedAgain() {
    Path folder = reader("", "   ", EVENT_FOLDER).readEventFolder();

    assertEquals(RESOURCES.resolve(EVENT_FOLDER), folder);
    assertTrue(output().contains("Путь к папке соревнования не может быть пустым"), output());
  }

  // Путь, скопированный через «Копировать как путь», приходит в кавычках: кавычки снимаются.
  @Test
  void quotesAroundEventFolderPathAreRemoved() {
    Path folder = reader("\"" + EVENT_FOLDER + "\"").readEventFolder();

    assertEquals(RESOURCES.resolve(EVENT_FOLDER), folder);
  }

  // Для режима года спрашивается папка года, например FOREST\2026: он разрешается в src\main\resources.
  @Test
  void yearFolderPathIsResolvedInResources() {
    Path folder = reader(YEAR_FOLDER).readYearFolder();

    assertEquals(RESOURCES.resolve(YEAR_FOLDER), folder);
    assertTrue(output().contains("Путь к папке года"), output());
  }

  // Путь, который существует от корня проекта (например src\main\resources\FOREST\2026, как в README), не меняется.
  @Test
  void existingRelativePathIsKeptAsIs() {
    String existing = RESOURCES.resolve(YEAR_FOLDER).toString();

    assertEquals(Path.of(existing), reader(existing).readYearFolder());
  }

  // Ввод закончился (EOF) до того, как введён путь: программа не должна зависнуть, а сообщает об этом по-русски.
  @Test
  void closedInputIsReportedInRussian() {
    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> reader().readEventFolder());

    assertTrue(exception.getMessage().contains("Ввод прерван"), exception.getMessage());
  }

  private RatingCalculationInputReader reader(String... lines) {
    BufferedReader in = new BufferedReader(new StringReader(String.join("\n", lines) + (lines.length == 0 ? "" : "\n")));
    PrintStream out = new PrintStream(output, true, StandardCharsets.UTF_8);
    return new RatingCalculationInputReader(in, out);
  }

  private String output() {
    return output.toString(StandardCharsets.UTF_8);
  }
}
