package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Row.MissingCellPolicy;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;

// Все файлы сохраняются в target/rating-excel-test-output и не удаляются после прогона, чтобы их можно было открыть вручную.
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RatingExcelGeneratorServiceTest {

  private static final int MALE_SHEET = 0;
  private static final int FEMALE_SHEET = 1;
  private static final int METADATA_SHEET = 2;
  private static final Path OUTPUT_ROOT = Path.of("target", "rating-excel-test-output");
  private static final Path EVENT_DIR = OUTPUT_ROOT.resolve("20260502_Онежская_весна_классика");
  private static final String RATING_FILE_NAME = "20260502_ранг.xlsx";
  private static final Path PREVIOUS_RATING_FILE = EVENT_DIR.resolve("20260420_ранг.xlsx");
  private static final Path PROTOCOL_FILE = EVENT_DIR.resolve("20260502 Онежская весна классика.pdf");
  // 13:55 UTC — это 16:55 по Москве; именно эта дата-время ожидается в метаданных.
  private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-22T13:55:00Z"), ZoneId.of("Europe/Moscow"));
  private static final List<String> HEADERS = List.of(
      "№", "ID участника", "Фамилия", "Имя", "Год рождения", "Команда", "Группа", "Ранг");

  private final RatingExcelGeneratorService service = new RatingExcelGeneratorService(CLOCK);

  @BeforeAll
  static void createEventDirectoryAndPreviousRating() throws IOException {
    Files.createDirectories(EVENT_DIR);
    // Предыдущий ранг нужен как существующий файл, на который ссылаются метаданные; его содержимое здесь не важно.
    try (XSSFWorkbook previous = new XSSFWorkbook();
         OutputStream out = Files.newOutputStream(PREVIOUS_RATING_FILE)) {
      previous.createSheet("Мужчины");
      previous.write(out);
    }
  }

  // Один файл содержит три листа: «Мужчины», «Женщины» и «Метаданные». Мужчины и женщины не смешиваются.
  @Test
  void generatesSingleRatingFileWithMaleFemaleAndMetadataSheets() throws IOException {
    RatingSheets sheet = sheet(
        entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "61.38"),
        entry("8c8340ab-4bd3-4af2-a467-9930a854a2a3", "Смирнова", AgeGroup.W18, "90.00"));

    generate(sheet, EVENT_DIR);

    assertTrue(Files.isRegularFile(EVENT_DIR.resolve(RATING_FILE_NAME)));
    try (XSSFWorkbook workbook = openWorkbook(EVENT_DIR.resolve(RATING_FILE_NAME))) {
      assertEquals(3, workbook.getNumberOfSheets());
      assertEquals("Мужчины", workbook.getSheetAt(MALE_SHEET).getSheetName());
      assertEquals("Женщины", workbook.getSheetAt(FEMALE_SHEET).getSheetName());
      assertEquals("Метаданные", workbook.getSheetAt(METADATA_SHEET).getSheetName());
    }
  }

  // Лист «Мужчины»: три мужчины с рангами 61,38; 100,00; 81,85. Сортировка по убыванию ранга даёт порядок
  // 100,00 → 81,85 → 61,38, а № — место в ранге: 1, 2, 3. Женщина с рангом 90,00 на этот лист не попадает.
  @Test
  void maleSheetContainsOnlyMenSortedByRankDescendingWithPlaceNumbers() throws IOException {
    RatingSheets sheet = sheet(
        entry("00b3d0f1-04eb-4122-adc2-1db38a559a78", "Иванов", AgeGroup.M18, "61.38"),
        entry("b7316fb6-02c2-4d4c-b587-d9dc2ca12f4b", "Петров", AgeGroup.M16, "100.00"),
        entry("a8f6d955-cd7e-44fe-b440-3b36cb7a5fa7", "Сидоров", AgeGroup.M35, "81.85"),
        entry("8c8340ab-4bd3-4af2-a467-9930a854a2a3", "Смирнова", AgeGroup.W18, "90.00"));

    generate(sheet, EVENT_DIR);

    List<List<String>> rows = rowsOf(RATING_FILE_NAME, MALE_SHEET);
    assertEquals(4, rows.size());
    assertEquals(List.of("1", "b7316fb6-02c2-4d4c-b587-d9dc2ca12f4b", "Петров", "Имя", "2000", "Команда", "M16", "100.00"), rows.get(1));
    assertEquals(List.of("2", "a8f6d955-cd7e-44fe-b440-3b36cb7a5fa7", "Сидоров", "Имя", "2000", "Команда", "M35", "81.85"), rows.get(2));
    assertEquals(List.of("3", "00b3d0f1-04eb-4122-adc2-1db38a559a78", "Иванов", "Имя", "2000", "Команда", "M18", "61.38"), rows.get(3));
  }

  // Лист «Женщины» строится по тем же правилам: сортировка по рангу и № с 1. Мужчина с рангом 100,00 сюда не попадает.
  @Test
  void femaleSheetContainsOnlyWomenSortedByRankDescending() throws IOException {
    RatingSheets sheet = sheet(
        entry("df24bd3a-0853-4d16-83ea-00a23a24e04a", "Белова", AgeGroup.W16, "70.50"),
        entry("d078879e-e294-4ddf-b3be-64cc3d0f7f08", "Орлова", AgeGroup.W35, "95.25"),
        entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00"));

    generate(sheet, EVENT_DIR);

    List<List<String>> rows = rowsOf(RATING_FILE_NAME, FEMALE_SHEET);
    assertEquals(3, rows.size());
    assertEquals(List.of("1", "d078879e-e294-4ddf-b3be-64cc3d0f7f08", "Орлова", "Имя", "2000", "Команда", "W35", "95.25"), rows.get(1));
    assertEquals(List.of("2", "df24bd3a-0853-4d16-83ea-00a23a24e04a", "Белова", "Имя", "2000", "Команда", "W16", "70.50"), rows.get(2));
  }

  // Заголовок каждого листа ранга содержит восемь колонок в требуемом порядке, все заголовки жирные.
  @Test
  void headerRowsAreBoldAndColumnsGoInRequiredOrder() throws IOException {
    generate(sheet(
        entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00"),
        entry("8c8340ab-4bd3-4af2-a467-9930a854a2a3", "Смирнова", AgeGroup.W18, "90.00")), EVENT_DIR);

    try (XSSFWorkbook workbook = openWorkbook(EVENT_DIR.resolve(RATING_FILE_NAME))) {
      for (int sheetIndex : List.of(MALE_SHEET, FEMALE_SHEET)) {
        Row header = workbook.getSheetAt(sheetIndex).getRow(0);
        for (int column = 0; column < HEADERS.size(); column++) {
          Cell cell = header.getCell(column);
          assertEquals(HEADERS.get(column), cell.getStringCellValue());
          assertTrue(((XSSFCellStyle) cell.getCellStyle()).getFont().getBold(),
              "Заголовок «" + HEADERS.get(column) + "» должен быть жирным");
        }
      }
    }
  }

  // Ранг 94,075 округляется по правилу HALF_UP до 94,08 (третий знак 5 → вверх) и пишется числом в ячейку
  // с форматом «0.00», поэтому в Excel отображается с двумя знаками.
  @Test
  void rankIsNumericCellRoundedToTwoDecimalsWithZeroTwoFormat() throws IOException {
    generate(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "94.075")), EVENT_DIR);

    try (XSSFWorkbook workbook = openWorkbook(EVENT_DIR.resolve(RATING_FILE_NAME))) {
      Cell rank = workbook.getSheetAt(MALE_SHEET).getRow(1).getCell(7);
      assertEquals(CellType.NUMERIC, rank.getCellType());
      assertEquals(94.08, rank.getNumericCellValue(), 1e-9);
      assertEquals("0.00", rank.getCellStyle().getDataFormatString());
    }
  }

  // Колонка «Фамилия» автоматически расширяется под самую длинную фамилию из 20 символов (20 × 256 единиц ширины Excel).
  @Test
  void columnsAreAutoSizedToContent() throws IOException {
    generate(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Ахметзянов-Гайнуллин", AgeGroup.M18, "100.00")), EVENT_DIR);

    try (XSSFWorkbook workbook = openWorkbook(EVENT_DIR.resolve(RATING_FILE_NAME))) {
      int lastNameColumnWidth = workbook.getSheetAt(MALE_SHEET).getColumnWidth(2);
      assertTrue(lastNameColumnWidth >= 20 * 256,
          "Колонка «Фамилия» слишком узкая: " + lastNameColumnWidth);
    }
  }

  // Год рождения может быть неизвестен (null). В ячейке он остаётся пустым, а не пишется как «null».
  @Test
  void unknownBirthYearIsWrittenAsEmptyCell() throws IOException {
    RatingEntry withoutYear = new RatingEntry(
        "dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Имя", "Фамилия", null, "Команда", AgeGroup.M18, new BigDecimal("100.00"));

    generate(sheet(withoutYear), EVENT_DIR);

    assertEquals("", rowsOf(RATING_FILE_NAME, MALE_SHEET).get(1).get(4));
  }

  // В сезоне только женщины: лист «Мужчины» всё равно создаётся, но содержит только заголовок (0 строк данных).
  @Test
  void maleSheetContainsHeaderOnlyWhenThereAreNoMen() throws IOException {
    generate(sheet(entry("8c8340ab-4bd3-4af2-a467-9930a854a2a3", "Смирнова", AgeGroup.W18, "100.00")), EVENT_DIR);

    List<List<String>> rows = rowsOf(RATING_FILE_NAME, MALE_SHEET);
    assertEquals(1, rows.size());
    assertEquals(HEADERS, rows.get(0));
  }

  // Дата-время генерации берётся из часов сервиса: 13:55 UTC = 16:55 по Москве.
  @Test
  void metadataContainsGenerationDateTime() throws IOException {
    generate(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00")), EVENT_DIR);

    assertEquals("22.11.2026 16:55:00", metadataOf(RATING_FILE_NAME).get("Дата и время генерации"));
  }

  // Метаданные указывают протокол, по которому обновлён ранг, и файл предыдущего ранга (только имена файлов).
  @Test
  void metadataContainsProtocolAndPreviousRatingFileNames() throws IOException {
    generate(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00")), EVENT_DIR);

    Map<String, String> metadata = metadataOf(RATING_FILE_NAME);
    assertEquals("20260502 Онежская весна классика.pdf", metadata.get("Файл протокола"));
    assertEquals("20260420_ранг.xlsx", metadata.get("Файл предыдущего ранга"));
  }

  // Дата соревнования извлекается из префикса имени папки: 20260502 → 02.05.2026.
  @Test
  void metadataContainsEventFolderSeriesAndDate() throws IOException {
    generate(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00")), EVENT_DIR);

    Map<String, String> metadata = metadataOf(RATING_FILE_NAME);
    assertEquals("20260502_Онежская_весна_классика", metadata.get("Соревнование"));
    assertEquals("02.05.2026", metadata.get("Дата соревнования"));
    assertEquals("FOREST", metadata.get("Зачёт"));
  }

  // Метаданные описывают весь файл, поэтому пола в них нет: мужчины и женщины разведены по листам.
  @Test
  void metadataDoesNotContainGender() throws IOException {
    generate(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00")), EVENT_DIR);

    assertFalse(metadataOf(RATING_FILE_NAME).containsKey("Пол"));
  }

  // Первый ранг сезона не имеет предыдущего файла: вместо имени в метаданных пишется понятная пометка.
  @Test
  void metadataSaysItIsFirstRatingWhenPreviousFileIsAbsent() throws IOException {
    service.generateRatingFile(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00")), EVENT_DIR, null, PROTOCOL_FILE);

    assertEquals("отсутствует (первый ранг)", metadataOf(RATING_FILE_NAME).get("Файл предыдущего ранга"));
  }

  @Test
  void missingPreviousRatingFileIsRejectedWithRussianMessage() {
    Path missing = EVENT_DIR.resolve("20250101_ранг.xlsx");

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> service.generateRatingFile(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00")), EVENT_DIR,
            missing, PROTOCOL_FILE));

    assertTrue(error.getMessage().contains("Файл предыдущего ранга не найден"), error.getMessage());
  }

  @Test
  void emptyRatingSheetIsRejectedWithRussianMessage() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> generate(sheet(), EVENT_DIR));

    assertEquals("Лист ранга пуст: нечего записывать в Excel-файл", error.getMessage());
  }

  @Test
  void missingTargetDirectoryIsRejectedWithRussianMessage() {
    Path missing = OUTPUT_ROOT.resolve("20260101_папки_не_существует");

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> generate(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00")), missing));

    assertTrue(error.getMessage().contains("не существует"), error.getMessage());
  }

  // Имя папки соревнования должно начинаться с даты ГГГГММДД_, иначе имя файла ранга не формируется.
  @Test
  void targetDirectoryWithoutDatePrefixIsRejectedWithRussianMessage() throws IOException {
    Path withoutDate = Files.createDirectories(OUTPUT_ROOT.resolve("Онежская_весна_классика"));

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> generate(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00")), withoutDate));

    assertTrue(error.getMessage().contains("ГГГГММДД"), error.getMessage());
  }

  // Итоговый пример для ручной проверки: выполняется последним и оставляет в папке файл с разнообразными данными
  // (пустая команда, неизвестный год рождения, разные группы). Лист «Мужчины»: 4 строки, «Женщины»: 3.
  @Test
  @Order(Integer.MAX_VALUE)
  void leavesRealisticSampleFilesForManualReview() throws IOException {
    RatingSheets sheet = sheet(
        new RatingEntry("b4ab4274-7803-4cc9-9628-eb8e4e8988e0", "Андрей", "Петров", 2010, "Истоки", AgeGroup.M16, new BigDecimal("100.00")),
        new RatingEntry("48182ce1-bcf8-449d-b9c9-3be9d52d273c", "Иван", "Сидоров", 1990, "Лидер", AgeGroup.M35, new BigDecimal("81.85")),
        new RatingEntry("679e6d11-4d04-4887-b526-2f3c68c5f5f4", "Олег", "Иванов", 2008, "", AgeGroup.M18, new BigDecimal("61.38")),
        new RatingEntry("11a2be76-c69c-4d78-9298-0380852d1ed3", "Сергей", "Кузнецов", null, "Карелия", AgeGroup.M55, new BigDecimal("47.05")),
        new RatingEntry("8c8340ab-4bd3-4af2-a467-9930a854a2a3", "Мария", "Смирнова", 2000, "Истоки", AgeGroup.W18, new BigDecimal("100.00")),
        new RatingEntry("bcd61822-3059-48bc-90f7-3a0431fdb7b0", "Елена", "Орлова", 1985, "Лидер", AgeGroup.W35, new BigDecimal("72.40")),
        new RatingEntry("12f5a180-de4a-40e3-8220-d9fb2a1824d6", "Анна", "Белова", 2012, "Карелия", AgeGroup.W14, new BigDecimal("55.10")));

    generate(sheet, EVENT_DIR);

    assertEquals(5, rowsOf(RATING_FILE_NAME, MALE_SHEET).size());
    assertEquals(4, rowsOf(RATING_FILE_NAME, FEMALE_SHEET).size());
  }

  @Test
  void nullRatingSheetIsRejected() {
    assertThrows(NullPointerException.class, () -> generate(null, EVENT_DIR));
  }

  @Test
  void nullTargetDirectoryIsRejected() {
    assertThrows(NullPointerException.class,
        () -> generate(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00")), null));
  }

  @Test
  void nullProtocolFileIsRejected() {
    assertThrows(NullPointerException.class,
        () -> service.generateRatingFile(sheet(entry("dcd61bc1-0e55-4673-8b9c-dbbd837516d6", "Иванов", AgeGroup.M18, "100.00")), EVENT_DIR,
            PREVIOUS_RATING_FILE, null));
  }

  private void generate(RatingSheets sheet, Path targetDirectory) {
    service.generateRatingFile(sheet, targetDirectory, PREVIOUS_RATING_FILE, PROTOCOL_FILE);
  }

  private static RatingSheets sheet(RatingEntry... entries) {
    return RatingSheets.of(RatingSeries.FOREST, List.of(entries));
  }

  private static RatingEntry entry(String id, String lastName, AgeGroup group, String rank) {
    return new RatingEntry(id, "Имя", lastName, 2000, "Команда", group, new BigDecimal(rank));
  }

  // Возвращает строки листа как текст, так же как они отображаются в Excel (ранг — с двумя знаками).
  private static List<List<String>> rowsOf(String fileName, int sheetIndex) throws IOException {
    DataFormatter formatter = new DataFormatter(Locale.ROOT);
    try (XSSFWorkbook workbook = openWorkbook(EVENT_DIR.resolve(fileName))) {
      List<List<String>> rows = new ArrayList<>();
      for (Row row : workbook.getSheetAt(sheetIndex)) {
        List<String> values = new ArrayList<>();
        for (int column = 0; column < HEADERS.size(); column++) {
          Cell cell = row.getCell(column, MissingCellPolicy.RETURN_BLANK_AS_NULL);
          values.add(cell == null ? "" : formatter.formatCellValue(cell));
        }
        rows.add(values);
      }
      return rows;
    }
  }

  // Читает лист «Метаданные» как пары «параметр → значение».
  private static Map<String, String> metadataOf(String fileName) throws IOException {
    DataFormatter formatter = new DataFormatter(Locale.ROOT);
    Map<String, String> metadata = new LinkedHashMap<>();
    try (XSSFWorkbook workbook = openWorkbook(EVENT_DIR.resolve(fileName))) {
      Sheet sheet = workbook.getSheetAt(METADATA_SHEET);
      for (Row row : sheet) {
        metadata.put(formatter.formatCellValue(row.getCell(0)), formatter.formatCellValue(row.getCell(1)));
      }
    }
    return metadata;
  }

  private static XSSFWorkbook openWorkbook(Path file) throws IOException {
    try (InputStream in = Files.newInputStream(file)) {
      return new XSSFWorkbook(in);
    }
  }
}
