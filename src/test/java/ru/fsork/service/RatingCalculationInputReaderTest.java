package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.RatingCalculationParams;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.StartType;

class RatingCalculationInputReaderTest {

  private static final String PROTOCOL = "FOREST/2026/20260502_Онежская_весна_классика/20260502 Онежская весна классика.pdf";

  private final ByteArrayOutputStream output = new ByteArrayOutputStream();

  // Номера выбора: уровень 3 — ONEGO_SPRING (третий в CompetitionLevel), зачёт 1 — FOREST, тип старта 1 — SEPARATE.
  @Test
  void readsAllParametersFromNumberedChoicesAndTexts() {
    String previous = Path.of("ratings", "20260420_ранг.xlsx").toString();

    RatingCalculationParams params = read("3", "1", "1", PROTOCOL, previous);

    assertEquals(CompetitionLevel.ONEGO_SPRING, params.level());
    assertEquals(RatingSeries.FOREST, params.series());
    assertEquals(StartType.SEPARATE, params.startType());
    assertEquals(PROTOCOL, params.protocolPath());
    assertEquals(Path.of(previous), params.previousRatingFile());
  }

  // Уровней девять. Ввод «abc», «0» и «10» — недопустимые номера: запрос повторяется, пока не введён «3».
  // Подсказка показывает допустимый диапазон.
  @Test
  void invalidChoiceIsAskedAgain() {
    RatingCalculationParams params = read("abc", "0", "10", "3", "1", "1", PROTOCOL, "");

    assertEquals(CompetitionLevel.ONEGO_SPRING, params.level());
    assertTrue(output().contains("от 1 до 9"), output());
  }

  // Пустой путь к протоколу не принимается: запрос повторяется, пока не введён непустой путь.
  @Test
  void blankProtocolPathIsAskedAgain() {
    RatingCalculationParams params = read("3", "1", "1", "", "   ", PROTOCOL, "");

    assertEquals(PROTOCOL, params.protocolPath());
  }

  // Пустой ввод вместо пути предыдущего ранга означает первый расчёт: предыдущего файла нет.
  @Test
  void blankPreviousRatingMeansFirstRating() {
    RatingCalculationParams params = read("3", "2", "2", PROTOCOL, "");

    assertEquals(RatingSeries.PARK, params.series());
    assertEquals(StartType.MASS, params.startType());
    assertNull(params.previousRatingFile());
  }

  // Путь из Проводника Windows может быть введён с обратными слэшами: протокол ищется в ресурсах, где разделитель — «/».
  @Test
  void backslashesInProtocolPathAreReplacedWithSlashes() {
    String windowsPath = PROTOCOL.replace('/', '\\');

    RatingCalculationParams params = read("3", "1", "1", windowsPath, "");

    assertEquals(PROTOCOL, params.protocolPath());
  }

  // Путь, скопированный через «Копировать как путь», приходит в кавычках: кавычки снимаются.
  @Test
  void quotesAroundPreviousRatingPathAreRemoved() {
    String previous = Path.of("ratings", "20260420_ранг.xlsx").toString();

    RatingCalculationParams params = read("3", "1", "1", PROTOCOL, "\"" + previous + "\"");

    assertEquals(Path.of(previous), params.previousRatingFile());
  }

  // Ввод закончился (EOF) до того, как введён параметр: программа не должна зависнуть, а сообщает об этом по-русски.
  @Test
  void closedInputIsReportedInRussian() {
    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> read("3", "1"));

    assertTrue(exception.getMessage().contains("Ввод прерван"), exception.getMessage());
  }

  // Перед первым вопросом выводится приветствие, а каждый вопрос подписан номером шага из пяти.
  @Test
  void promptsShowHeaderAndStepNumbers() {
    read("3", "1", "1", PROTOCOL, "");

    String text = output();
    assertTrue(text.startsWith("Введите необходимые для расчёта данные"), text);
    assertTrue(text.contains("Шаг 1/5. Уровень соревнования"), text);
    assertTrue(text.contains("Шаг 2/5. Зачёт"), text);
    assertTrue(text.contains("Шаг 3/5. Тип старта"), text);
    assertTrue(text.contains("Шаг 4/5. Путь к протоколу"), text);
    assertTrue(text.contains("Шаг 5/5. Путь к предыдущему рангу"), text);
  }

  // Оба пути вводятся относительно одной папки: src\main\resources. Обе подсказки называют эту папку.
  @Test
  void pathPromptsNameTheFolderTheyAreRelativeTo() {
    read("3", "1", "1", PROTOCOL, "");

    String text = output();
    assertTrue(text.contains("Шаг 4/5. Путь к протоколу относительно папки src\\main\\resources"), text);
    assertTrue(text.contains("Шаг 5/5. Путь к предыдущему рангу относительно папки src\\main\\resources"), text);
    assertFalse(text.contains("относительно папки проекта"), text);
  }

  private RatingCalculationParams read(String... lines) {
    BufferedReader in = new BufferedReader(new StringReader(String.join("\n", lines) + "\n"));
    PrintStream out = new PrintStream(output, true, StandardCharsets.UTF_8);
    return new RatingCalculationInputReader(in, out).read();
  }

  private String output() {
    return output.toString(StandardCharsets.UTF_8);
  }
}
