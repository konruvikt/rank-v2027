package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;

class RatingExcelParserServiceTest {

  private static final List<String> HEADERS = List.of(
      "№", "ID участника", "Фамилия", "Имя", "Год рождения", "Команда", "Группа", "Ранг");

  private final RatingExcelParserService service = new RatingExcelParserService();

  @TempDir
  Path tempDir;

  // Лист «Мужчины»: id m-1, Иванов Иван, 2010 г.р., команда «Лидер», группа M14, ранг 61,38 — читается как есть.
  // Лист «Женщины»: участница без года рождения и без команды (пустые ячейки) — год null, команда пустая строка.
  // Ранг 90 записан числом без дробной части, после чтения он приводится к двум знакам: 90,00.
  @Test
  void readsMaleAndFemaleEntriesWithIdsNamesYearsTeamsGroupsAndRanks() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "FOREST",
        List.<Object[]>of(row(1, "m-1", "Иванов", "Иван", 2010, "Лидер", "M14", 61.38)),
        List.<Object[]>of(row(1, "w-1", "Смирнова", "Мария", null, "", "W18", 90)));

    RatingSheets sheets = service.parse(file, RatingSeries.FOREST);

    assertEquals(List.of(new RatingEntry("m-1", "Иван", "Иванов", 2010, "Лидер", AgeGroup.M14,
        new BigDecimal("61.38"))), sheets.male().entries());
    assertEquals(List.of(new RatingEntry("w-1", "Мария", "Смирнова", null, "", AgeGroup.W18,
        new BigDecimal("90.00"))), sheets.female().entries());
  }

  // Лист «Женщины» без строк данных (только заголовок) означает, что женщин в ранге нет.
  @Test
  void sheetWithOnlyHeaderGivesNoEntries() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "FOREST",
        List.<Object[]>of(row(1, "m-1", "Иванов", "Иван", 2010, "Лидер", "M14", 100)),
        List.of());

    RatingSheets sheets = service.parse(file, RatingSeries.FOREST);

    assertEquals(1, sheets.male().entries().size());
    assertTrue(sheets.female().entries().isEmpty());
  }

  // В файле записан зачёт PARK, а расчёт ведётся по FOREST: ранги разных зачётов смешивать нельзя.
  @Test
  void ratingOfAnotherSeriesIsRejectedWithRussianMessage() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "PARK", List.of(), List.of());

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.parse(file, RatingSeries.FOREST));

    assertTrue(exception.getMessage().contains("PARK"), exception.getMessage());
    assertTrue(exception.getMessage().contains("FOREST"), exception.getMessage());
  }

  // Группа «M99» не существует. Ошибка должна указать значение и номер строки в листе (заголовок — строка 1, данные — со строки 2).
  @Test
  void unknownAgeGroupIsRejectedWithRowNumber() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "FOREST",
        List.<Object[]>of(row(1, "m-1", "Иванов", "Иван", 2010, "Лидер", "M99", 100)),
        List.of());

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.parse(file, RatingSeries.FOREST));

    assertTrue(exception.getMessage().contains("M99"), exception.getMessage());
    assertTrue(exception.getMessage().contains("строка 2"), exception.getMessage());
  }

  // Участница из группы W18 в листе «Мужчины» не должна попасть в ранг мужчин: это ошибка данных.
  @Test
  void womanInMaleSheetIsRejected() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "FOREST",
        List.<Object[]>of(row(1, "w-1", "Смирнова", "Мария", 2000, "Лидер", "W18", 90)),
        List.of());

    assertThrows(IllegalArgumentException.class, () -> service.parse(file, RatingSeries.FOREST));
  }

  @Test
  void missingFileIsRejectedWithRussianMessage() {
    Path missing = tempDir.resolve("нет_такого_ранга.xlsx");

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.parse(missing, RatingSeries.FOREST));

    assertTrue(exception.getMessage().contains("не найден"), exception.getMessage());
  }

  // Ранг, записанный RatingExcelGeneratorService, читается обратно без потерь: те же id, годы, команды, группы и ранги.
  // Порядок записей совпадает с сортировкой по рангу (100,00 → 81,85 → 61,38), поэтому сравнение списков корректно.
  @Test
  void ratingWrittenByGeneratorIsReadBackUnchanged() {
    Path eventDir = tempDir.resolve("20260502_Онежская_весна_классика");
    RatingSheets written = RatingSheets.of(RatingSeries.FOREST, List.of(
        new RatingEntry("m-1", "Иван", "Иванов", 2010, "Лидер", AgeGroup.M14, new BigDecimal("100.00")),
        new RatingEntry("m-2", "Олег", "Сидоров", null, "", AgeGroup.M35, new BigDecimal("81.85")),
        new RatingEntry("w-1", "Мария", "Смирнова", 2000, "Истоки", AgeGroup.W18, new BigDecimal("61.38"))));
    new RatingExcelGeneratorService().generateRatingFile(written, createDirectory(eventDir), null,
        eventDir.resolve("20260502 Онежская весна классика.pdf"));

    RatingSheets read = service.parse(eventDir.resolve("20260502_ранг.xlsx"), RatingSeries.FOREST);

    assertEquals(written, read);
  }

  private Path writeRatingFile(Path file, String seriesName, List<Object[]> maleRows, List<Object[]> femaleRows)
      throws IOException {
    try (XSSFWorkbook workbook = new XSSFWorkbook();
         OutputStream out = Files.newOutputStream(file)) {
      writeSheet(workbook.createSheet("Мужчины"), maleRows);
      writeSheet(workbook.createSheet("Женщины"), femaleRows);
      writeRow(workbook.createSheet("Метаданные").createRow(0), "Зачёт", seriesName);
      workbook.write(out);
    }
    return file;
  }

  private static void writeSheet(Sheet sheet, List<Object[]> rows) {
    writeRow(sheet.createRow(0), HEADERS.toArray());
    for (int index = 0; index < rows.size(); index++) {
      writeRow(sheet.createRow(index + 1), rows.get(index));
    }
  }

  // null означает пустую ячейку: в файле ячейки нет, при чтении она даёт пустое значение.
  private static void writeRow(Row row, Object... values) {
    for (int column = 0; column < values.length; column++) {
      Object value = values[column];
      if (value == null) {
        continue;
      }
      Cell cell = row.createCell(column);
      if (value instanceof Number number) {
        cell.setCellValue(number.doubleValue());
      } else {
        cell.setCellValue(value.toString());
      }
    }
  }

  private static Object[] row(Object... values) {
    return values;
  }

  private static Path createDirectory(Path directory) {
    try {
      return Files.createDirectories(directory);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
