package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingFileRequest;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;

class RatingExcelParserServiceTest {

  // Порядок значений в тестовых строках: id, фамилия, имя, год рождения, команда, группа, ранг.
  private static final List<String> VALUE_TITLES = List.of(
      RatingColumn.PARTICIPANT_ID.title(), RatingColumn.LAST_NAME.title(), RatingColumn.FIRST_NAME.title(),
      RatingColumn.BIRTH_YEAR.title(), RatingColumn.TEAM.title(), RatingColumn.GROUP.title(),
      RatingColumn.RANK.title());
  private static final List<String> HEADERS = List.of(
      RatingColumn.PLACE.title(), RatingColumn.LAST_NAME.title(), RatingColumn.FIRST_NAME.title(),
      RatingColumn.BIRTH_YEAR.title(), RatingColumn.TEAM.title(), RatingColumn.GROUP.title(),
      RatingColumn.RANK.title(), RatingColumn.PREVIOUS_RANK.title(), RatingColumn.RANK_CHANGE.title(),
      RatingColumn.PREVIOUS_PLACE.title(), RatingColumn.PLACE_CHANGE.title(), RatingColumn.PARTICIPANT_ID.title());

  private final RatingExcelParserService service = new RatingExcelParserService();

  @TempDir
  Path tempDir;

  // Лист «Мужчины»: id m-1, Иванов Иван, 2010 г.р., команда «Лидер», группа M14, ранг 61,38 — читается как есть.
  // Лист «Женщины»: участница без года рождения и без команды (пустые ячейки) — год null, команда пустая строка.
  // Ранг 90 записан числом без дробной части, после чтения он приводится к двум знакам: 90,00.
  // Столбцы предыдущего ранга и изменения в файле есть, но парсеру не нужны — они игнорируются.
  @Test
  void readsMaleAndFemaleEntriesWithIdsNamesYearsTeamsGroupsAndRanks() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "FOREST", HEADERS,
        List.<Object[]>of(rowOf(HEADERS, "m-1", "Иванов", "Иван", 2010, "Лидер", "М14", 61.38)),
        List.<Object[]>of(rowOf(HEADERS, "w-1", "Смирнова", "Мария", null, "", "Ж18", 90)));

    RatingSheets sheets = service.parse(file, RatingSeries.FOREST);

    assertEquals(List.of(new RatingEntry("m-1", "Иван", "Иванов", 2010, "Лидер", AgeGenderGroup.M14,
        new BigDecimal("61.38"))), sheets.male().entries());
    assertEquals(List.of(new RatingEntry("w-1", "Мария", "Смирнова", null, "", AgeGenderGroup.W18,
        new BigDecimal("90.00"))), sheets.female().entries());
  }

  // Группы в файлах до перехода на кириллицу записаны латиницей (M21A); они читаются так же, как «М21А».
  @Test
  void latinGroupNamesOfOlderFilesAreStillRead() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "FOREST", HEADERS,
        List.<Object[]>of(rowOf(HEADERS, "m-1", "Иванов", "Иван", 2010, "Лидер", "M21A", 61.38)), List.of());

    RatingSheets sheets = service.parse(file, RatingSeries.FOREST);

    assertEquals(AgeGenderGroup.M21A, sheets.male().entries().get(0).group());
  }

  // Файлы рангов, созданные до переименования, содержат столбец «Ранг соревнования участника» (Ri = 120,00).
  // Он читается как тот же Ri, иначе кэш предыдущего старта считается отсутствующим.
  @Test
  void competitionRankOfOlderFilesWithLegacyTitleIsStillRead() throws IOException {
    List<String> legacyHeaders = List.of(RatingColumn.PLACE.title(), RatingColumn.LAST_NAME.title(),
        RatingColumn.FIRST_NAME.title(), RatingColumn.BIRTH_YEAR.title(), RatingColumn.TEAM.title(),
        RatingColumn.GROUP.title(), RatingColumn.RANK.title(), "Ранг соревнования участника",
        RatingColumn.PARTICIPANT_ID.title());
    Path file = writeRatingFile(tempDir.resolve("legacy.xlsx"), "FOREST", legacyHeaders,
        List.<Object[]>of(new Object[] {1, "Иванов", "Иван", 2010, "Лидер", "М14", 100, 120, "m-1"}), List.of());

    RatingSheets sheets = service.parse(file, RatingSeries.FOREST);

    assertEquals(new BigDecimal("120.00"), sheets.male().entries().get(0).competitionRank());
  }

  // Столбцы читаются по заголовкам, а не по позициям: старый макет, где «ID участника» стоит во втором столбце
  // (сразу после номера), читается так же, как новый.
  @Test
  void columnsAreFoundByTitleRegardlessOfOrder() throws IOException {
    List<String> oldLayout = List.of(RatingColumn.PLACE.title(), RatingColumn.PARTICIPANT_ID.title(),
        RatingColumn.LAST_NAME.title(), RatingColumn.FIRST_NAME.title(), RatingColumn.BIRTH_YEAR.title(),
        RatingColumn.TEAM.title(), RatingColumn.GROUP.title(), RatingColumn.RANK.title());
    Path file = writeRatingFile(tempDir.resolve("old.xlsx"), "FOREST", oldLayout,
        List.<Object[]>of(rowOf(oldLayout, "m-1", "Иванов", "Иван", 2010, "Лидер", "M14", 100)),
        List.of());

    RatingSheets sheets = service.parse(file, RatingSeries.FOREST);

    assertEquals(List.of(new RatingEntry("m-1", "Иван", "Иванов", 2010, "Лидер", AgeGenderGroup.M14,
        new BigDecimal("100.00"))), sheets.male().entries());
  }

  // В листе нет столбца «Текущий ранг»: ошибка на русском языке называет отсутствующий столбец и лист.
  @Test
  void missingRequiredColumnIsRejectedWithRussianMessageNamingColumn() throws IOException {
    List<String> withoutRank = List.of(RatingColumn.PLACE.title(), RatingColumn.PARTICIPANT_ID.title(),
        RatingColumn.LAST_NAME.title(), RatingColumn.FIRST_NAME.title(), RatingColumn.BIRTH_YEAR.title(),
        RatingColumn.TEAM.title(), RatingColumn.GROUP.title());
    Path file = writeRatingFile(tempDir.resolve("no_rank.xlsx"), "FOREST", withoutRank, List.of(), List.of());

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.parse(file, RatingSeries.FOREST));

    assertTrue(exception.getMessage().contains("«Текущий ранг»"), exception.getMessage());
    assertTrue(exception.getMessage().contains("«Мужчины»"), exception.getMessage());
  }

  // Лист «Женщины» без строк данных (только заголовок) означает, что женщин в ранге нет.
  @Test
  void sheetWithOnlyHeaderGivesNoEntries() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "FOREST", HEADERS,
        List.<Object[]>of(rowOf(HEADERS, "m-1", "Иванов", "Иван", 2010, "Лидер", "M14", 100)),
        List.of());

    RatingSheets sheets = service.parse(file, RatingSeries.FOREST);

    assertEquals(1, sheets.male().entries().size());
    assertTrue(sheets.female().entries().isEmpty());
  }

  // В файле записан зачёт PARK, а расчёт ведётся по FOREST: ранги разных зачётов смешивать нельзя.
  @Test
  void ratingOfAnotherSeriesIsRejectedWithRussianMessage() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "PARK", HEADERS, List.of(), List.of());

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.parse(file, RatingSeries.FOREST));

    assertTrue(exception.getMessage().contains("PARK"), exception.getMessage());
    assertTrue(exception.getMessage().contains("FOREST"), exception.getMessage());
  }

  // Группа «M99» не существует. Ошибка должна указать значение и номер строки в листе (заголовок — строка 1, данные — со строки 2).
  @Test
  void unknownAgeGroupIsRejectedWithRowNumber() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "FOREST", HEADERS,
        List.<Object[]>of(rowOf(HEADERS, "m-1", "Иванов", "Иван", 2010, "Лидер", "M99", 100)),
        List.of());

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.parse(file, RatingSeries.FOREST));

    assertTrue(exception.getMessage().contains("M99"), exception.getMessage());
    assertTrue(exception.getMessage().contains("строка 2"), exception.getMessage());
  }

  // Участница из группы W18 в листе «Мужчины» не должна попасть в ранг мужчин: это ошибка данных.
  @Test
  void womanInMaleSheetIsRejected() throws IOException {
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "FOREST", HEADERS,
        List.<Object[]>of(rowOf(HEADERS, "w-1", "Смирнова", "Мария", 2000, "Лидер", "W18", 90)),
        List.of());

    assertThrows(IllegalArgumentException.class, () -> service.parse(file, RatingSeries.FOREST));
  }

  // Строка 3 листа «Мужчины» пуста: остаётся после удаления участника из файла (ячеек нет или все ячейки пустые).
  // Такая строка не участник, ошибки быть не должно; участники до и после неё читаются.
  @Test
  void blankRowsInSheetAreSkipped() throws IOException {
    Object[] rowWithEmptyCells = new Object[HEADERS.size()];
    Arrays.fill(rowWithEmptyCells, "");
    Path file = writeRatingFile(tempDir.resolve("rating.xlsx"), "FOREST", HEADERS,
        List.<Object[]>of(rowOf(HEADERS, "m-1", "Иванов", "Иван", 2010, "Лидер", "M14", 100),
            new Object[HEADERS.size()],
            rowWithEmptyCells,
            rowOf(HEADERS, "m-2", "Петров", "Пётр", 2011, "Лидер", "M12", 50)),
        List.of());

    RatingSheets sheets = service.parse(file, RatingSeries.FOREST);

    assertEquals(List.of(
        new RatingEntry("m-1", "Иван", "Иванов", 2010, "Лидер", AgeGenderGroup.M14, new BigDecimal("100.00")),
        new RatingEntry("m-2", "Пётр", "Петров", 2011, "Лидер", AgeGenderGroup.M12, new BigDecimal("50.00"))),
        sheets.male().entries());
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
  void ratingWrittenByGeneratorIsReadBackUnchanged() throws IOException {
    Path eventDir = Files.createDirectories(tempDir.resolve("20260502_Онежская_весна_классика"));
    RatingSheets written = RatingSheets.of(RatingSeries.FOREST, List.of(
        new RatingEntry("m-1", "Иван", "Иванов", 2010, "Лидер", AgeGenderGroup.M14, new BigDecimal("100.00")),
        new RatingEntry("m-2", "Олег", "Сидоров", null, "", AgeGenderGroup.M35, new BigDecimal("81.85")),
        new RatingEntry("w-1", "Мария", "Смирнова", 2000, "Истоки", AgeGenderGroup.W18, new BigDecimal("61.38"))));
    new RatingExcelGeneratorService().generateRatingFile(new RatingFileRequest(written,
        RatingSheets.of(RatingSeries.FOREST, List.of()), eventDir, null,
        eventDir.resolve("20260502 Онежская весна классика.pdf")));

    RatingSheets read = service.parse(eventDir.resolve("20260502_ранг.xlsx"), RatingSeries.FOREST);

    assertEquals(written, read);
  }

  // Ri (ранг соревнования участника) — кэш для расчёта следующих стартов: записывается отдельным столбцом и читается
  // обратно. У участника без Ri ячейка пустая, после чтения Ri равен null.
  @Test
  void competitionRankIsWrittenAndReadBackAsCache() throws IOException {
    Path eventDir = Files.createDirectories(tempDir.resolve("20260516_Второй_старт"));
    RatingSheets written = RatingSheets.of(RatingSeries.FOREST, List.of(
        new RatingEntry("m-1", "Иван", "Иванов", 2010, "Лидер", AgeGenderGroup.M14, new BigDecimal("100.00"),
            new BigDecimal("120.00")),
        new RatingEntry("w-1", "Мария", "Смирнова", 2000, "Истоки", AgeGenderGroup.W18, new BigDecimal("61.38"), null)));
    new RatingExcelGeneratorService().generateRatingFile(new RatingFileRequest(written,
        RatingSheets.of(RatingSeries.FOREST, List.of()), eventDir, null,
        eventDir.resolve("20260516 Второй старт.pdf")));

    RatingSheets read = service.parse(eventDir.resolve("20260516_ранг.xlsx"), RatingSeries.FOREST);

    assertEquals(written, read);
    assertEquals(new BigDecimal("120.00"), read.male().entries().get(0).competitionRank());
    assertNull(read.female().entries().get(0).competitionRank());
  }

  // ТР до нормировки (неприведённый) записывается отдельным столбцом и читается обратно: из него берётся Ri
  // единственного финишёра в следующем старте. У участника без неприведённого ТР ячейка пустая, после чтения — null.
  @Test
  void rawCurrentRankIsWrittenAndReadBack() throws IOException {
    Path eventDir = Files.createDirectories(tempDir.resolve("20260516_Второй_старт"));
    RatingSheets written = RatingSheets.of(RatingSeries.FOREST, List.of(
        new RatingEntry("m-1", "Иван", "Иванов", 2010, "Лидер", AgeGenderGroup.M14, new BigDecimal("100.00"),
            new BigDecimal("120.00"), List.of(), new BigDecimal("137.50"), null),
        new RatingEntry("w-1", "Мария", "Смирнова", 2000, "Истоки", AgeGenderGroup.W18, new BigDecimal("61.38"), null)));
    new RatingExcelGeneratorService().generateRatingFile(new RatingFileRequest(written,
        RatingSheets.of(RatingSeries.FOREST, List.of()), eventDir, null,
        eventDir.resolve("20260516 Второй старт.pdf")));

    RatingSheets read = service.parse(eventDir.resolve("20260516_ранг.xlsx"), RatingSeries.FOREST);

    assertEquals(new BigDecimal("137.50"), read.male().entries().get(0).rawCurrentRank());
    assertNull(read.female().entries().get(0).rawCurrentRank());
  }

  // Столбец Ri определяется по заголовку: файл без него (созданный до появления Ri) распознаётся, файл с ним — нет.
  @Test
  void hasCompetitionRankColumnDetectsFilesWithoutIt() throws IOException {
    Path withoutRank = writeRatingFile(tempDir.resolve("no_ri.xlsx"), "FOREST", HEADERS, List.of(), List.of());
    List<String> withRankHeaders = new java.util.ArrayList<>(HEADERS);
    withRankHeaders.add(RatingColumn.COMPETITION_RANK.title());
    Path withRank = writeRatingFile(tempDir.resolve("ri.xlsx"), "FOREST", withRankHeaders, List.of(), List.of());

    assertFalse(service.hasCompetitionRankColumn(withoutRank));
    assertTrue(service.hasCompetitionRankColumn(withRank));
  }

  private Path writeRatingFile(Path file, String seriesName, List<String> headers, List<Object[]> maleRows,
      List<Object[]> femaleRows) throws IOException {
    try (XSSFWorkbook workbook = new XSSFWorkbook();
         OutputStream out = Files.newOutputStream(file)) {
      writeSheet(workbook.createSheet("Мужчины"), headers, maleRows);
      writeSheet(workbook.createSheet("Женщины"), headers, femaleRows);
      writeRow(workbook.createSheet("Метаданные").createRow(0), "Зачёт", seriesName);
      workbook.write(out);
    }
    return file;
  }

  private static void writeSheet(Sheet sheet, List<String> headers, List<Object[]> rows) {
    writeRow(sheet.createRow(0), headers.toArray());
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

  // Строка данных в порядке столбцов листа: значения раскладываются по заголовкам, отсутствующие столбцы пропускаются.
  private static Object[] rowOf(List<String> headers, Object... values) {
    Object[] row = new Object[headers.size()];
    for (int index = 0; index < values.length; index++) {
      int column = headers.indexOf(VALUE_TITLES.get(index));
      if (column >= 0) {
        row[column] = values[index];
      }
    }
    return row;
  }
}
