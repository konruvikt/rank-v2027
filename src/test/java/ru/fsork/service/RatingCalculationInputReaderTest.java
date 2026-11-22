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
import ru.fsork.dto.CalculationMode;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.RatingCalculationParams;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.SeasonStart;
import ru.fsork.dto.StartSettings;
import ru.fsork.dto.StartType;
import ru.fsork.dto.YearSequenceParams;

class RatingCalculationInputReaderTest {

  private static final String PROTOCOL = "FOREST/2026/20260502_Онежская_весна_классика/20260502 Онежская весна классика.pdf";

  private final ByteArrayOutputStream output = new ByteArrayOutputStream();

  // Номера выбора: уровень 4 — ONEGO_SPRING (четвёртый в CompetitionLevel), зачёт 1 — FOREST, тип старта 1 — SEPARATE.
  @Test
  void readsAllParametersFromNumberedChoicesAndTexts() {
    String previous = Path.of("ratings", "20260420_ранг.xlsx").toString();

    RatingCalculationParams params = read("4", "1", "1", PROTOCOL, previous);

    assertEquals(CompetitionLevel.ONEGO_SPRING, params.level());
    assertEquals(RatingSeries.FOREST, params.series());
    assertEquals(StartType.SEPARATE, params.startType());
    assertEquals(PROTOCOL, params.protocolPath());
    assertEquals(Path.of(previous), params.previousRatingFile());
  }

  // Уровней шесть. Ввод «abc», «0» и «7» — недопустимые номера: запрос повторяется, пока не введён «4».
  // Подсказка показывает допустимый диапазон.
  @Test
  void invalidChoiceIsAskedAgain() {
    RatingCalculationParams params = read("abc", "0", "7", "4", "1", "1", PROTOCOL, "");

    assertEquals(CompetitionLevel.ONEGO_SPRING, params.level());
    assertTrue(output().contains("от 1 до 6"), output());
  }

  // Пустой путь к протоколу не принимается: запрос повторяется, пока не введён непустой путь.
  @Test
  void blankProtocolPathIsAskedAgain() {
    RatingCalculationParams params = read("4", "1", "1", "", "   ", PROTOCOL, "");

    assertEquals(PROTOCOL, params.protocolPath());
  }

  // Пустой ввод вместо пути предыдущего ранга означает первый расчёт: предыдущего файла нет.
  @Test
  void blankPreviousRatingMeansFirstRating() {
    RatingCalculationParams params = read("4", "2", "2", PROTOCOL, "");

    assertEquals(RatingSeries.PARK, params.series());
    assertEquals(StartType.MASS, params.startType());
    assertNull(params.previousRatingFile());
  }

  // Путь из Проводника Windows может быть введён с обратными слэшами: протокол ищется в ресурсах, где разделитель — «/».
  @Test
  void backslashesInProtocolPathAreReplacedWithSlashes() {
    String windowsPath = PROTOCOL.replace('/', '\\');

    RatingCalculationParams params = read("4", "1", "1", windowsPath, "");

    assertEquals(PROTOCOL, params.protocolPath());
  }

  // Путь, скопированный через «Копировать как путь», приходит в кавычках: кавычки снимаются.
  @Test
  void quotesAroundPreviousRatingPathAreRemoved() {
    String previous = Path.of("ratings", "20260420_ранг.xlsx").toString();

    RatingCalculationParams params = read("4", "1", "1", PROTOCOL, "\"" + previous + "\"");

    assertEquals(Path.of(previous), params.previousRatingFile());
  }

  // Ввод закончился (EOF) до того, как введён параметр: программа не должна зависнуть, а сообщает об этом по-русски.
  @Test
  void closedInputIsReportedInRussian() {
    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> read("4", "1"));

    assertTrue(exception.getMessage().contains("Ввод прерван"), exception.getMessage());
  }

  // Перед первым вопросом выводится приветствие, а каждый вопрос подписан номером шага из пяти.
  @Test
  void promptsShowHeaderAndStepNumbers() {
    read("4", "1", "1", PROTOCOL, "");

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
    read("4", "1", "1", PROTOCOL, "");

    String text = output();
    assertTrue(text.contains("Шаг 4/5. Путь к протоколу относительно папки src\\main\\resources"), text);
    assertTrue(text.contains("Шаг 5/5. Путь к предыдущему рангу относительно папки src\\main\\resources"), text);
    assertFalse(text.contains("относительно папки проекта"), text);
  }

  // Режимы: 1 — один старт, 2 — последовательный расчёт всех стартов года. Номер вне диапазона повторяется запрос.
  @Test
  void calculationModeIsChosenByNumber() {
    assertEquals(CalculationMode.YEAR_SEQUENCE, reader("9", "2").readMode());
    assertEquals(CalculationMode.SINGLE_START, reader("1").readMode());
    assertTrue(output().contains("от 1 до 2"), output());
  }

  // Год вводится четырьмя цифрами: «26» не принимается, запрос повторяется. Зачёт — номером, Enter — первый ранг.
  @Test
  void yearSequenceAsksYearSeriesAndAllowsEmptyPreviousRating() {
    YearSequenceParams params = reader("26", "2026", "1", "").readYearSequence();

    assertEquals(new YearSequenceParams(2026, RatingSeries.FOREST, null), params);
    assertTrue(output().contains("год из четырёх цифр"), output());
  }

  // Путь к предыдущему рангу в последовательном режиме задаётся так же, как для одного старта.
  @Test
  void yearSequenceKeepsPreviousRatingPath() {
    String previous = Path.of("FOREST", "2025", "20250928_ранг.xlsx").toString();

    YearSequenceParams params = reader("2026", "2", previous).readYearSequence();

    assertEquals(new YearSequenceParams(2026, RatingSeries.PARK, Path.of(previous)), params);
  }

  // Для каждого старта спрашиваются уровень и тип старта. Протокол уже известен из папки старта и не спрашивается.
  @Test
  void startSettingsAreAskedWithoutProtocolPrompt() {
    SeasonStart start = new SeasonStart("20260502_Онежская_весна_классика", PROTOCOL);

    StartSettings settings = reader("4", "1").readStartSettings(start);

    assertEquals(new StartSettings(CompetitionLevel.ONEGO_SPRING, StartType.SEPARATE), settings);
    String text = output();
    assertTrue(text.contains("20260502_Онежская_весна_классика"), text);
    assertFalse(text.contains("Путь к протоколу"), text);
  }

  private RatingCalculationParams read(String... lines) {
    return reader(lines).read();
  }

  private RatingCalculationInputReader reader(String... lines) {
    BufferedReader in = new BufferedReader(new StringReader(String.join("\n", lines) + "\n"));
    PrintStream out = new PrintStream(output, true, StandardCharsets.UTF_8);
    return new RatingCalculationInputReader(in, out);
  }

  private String output() {
    return output.toString(StandardCharsets.UTF_8);
  }
}
