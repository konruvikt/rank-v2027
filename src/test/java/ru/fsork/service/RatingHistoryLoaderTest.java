package ru.fsork.service;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingFileRequest;
import ru.fsork.dto.RatingHistory;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Каждый старт в тестах содержит одного участника p1 с уникальным Ri, поэтому порядок стартов в истории проверяется по Ri.
// Окно хранит текущий старт и предыдущие: при окне в три старта загружается не более двух предыдущих.
class RatingHistoryLoaderTest {

  private static final String CURRENT = "20260505_Текущий";
  private static final String FIRST = "20260502_Первый";
  private static final String SECOND = "20260503_Второй";
  private static final String THIRD = "20260504_Третий";
  private static final String LAST_YEAR_FINAL = "20250928_Финал";

  @TempDir
  Path tempDir;

  private final RatingHistoryLoader threeStartWindow = new RatingHistoryLoader(3);

  // Предыдущие старты загружаются от старого к новому; старт после текущего (20260601) не загружается.
  // latestRating — ТР последнего предыдущего старта (SECOND), latestRatingFile — его файл ранга.
  @Test
  void previousStartsAreLoadedChronologicallyUpToCurrentEvent() throws IOException {
    Path yearFolder = yearFolder("2026");
    writeStart(yearFolder, FIRST, entry("p1", 100, 90));
    writeStart(yearFolder, SECOND, entry("p1", 80, 70));
    writeStart(yearFolder, "20260601_После", entry("p1", 1, 1));
    Path current = startFolder(yearFolder, CURRENT);

    RatingHistory history = new RatingHistoryLoader(10).load(current, RatingSeries.FOREST);

    assertEquals(List.of(90, 70), competitionRanksOf(history));
    assertEquals(0, new BigDecimal("80.00").compareTo(history.latestRating().entries().get(0).currentRank()));
    assertEquals("20260503_ранг.xlsx", history.latestRatingFile().getFileName().toString());
  }

  // Имена предыдущих стартов окна (папки) идут от старого к новому; для метаданных нужны именно они.
  @Test
  void startNamesOfWindowAreListedChronologically() throws IOException {
    Path yearFolder = yearFolder("2026");
    writeStart(yearFolder, FIRST, entry("p1", 100, 90));
    writeStart(yearFolder, SECOND, entry("p1", 80, 70));
    Path current = startFolder(yearFolder, CURRENT);

    RatingHistory history = new RatingHistoryLoader(10).load(current, RatingSeries.FOREST);

    assertEquals(List.of(FIRST, SECOND), history.startNames());
  }

  // Ri берётся из кэша предыдущего старта: в файле FIRST у p1 записан Ri = 90, это значение попадает в историю.
  @Test
  void competitionRankIsTakenFromCachedStartFile() throws IOException {
    Path yearFolder = yearFolder("2026");
    writeStart(yearFolder, FIRST, entry("p1", 100, 90));
    Path current = startFolder(yearFolder, CURRENT);

    RatingHistory history = threeStartWindow.load(current, RatingSeries.FOREST);

    assertEquals(List.of(90), competitionRanksOf(history));
  }

  // Предыдущих стартов три, а окно из трёх стартов хранит два предыдущих: FIRST (Ri 100) выходит из окна.
  @Test
  void historyIsLimitedToWindowSizeMinusOne() throws IOException {
    Path yearFolder = yearFolder("2026");
    writeStart(yearFolder, FIRST, entry("p1", 100, 100));
    writeStart(yearFolder, SECOND, entry("p1", 90, 90));
    writeStart(yearFolder, THIRD, entry("p1", 80, 80));
    Path current = startFolder(yearFolder, CURRENT);

    RatingHistory history = threeStartWindow.load(current, RatingSeries.FOREST);

    assertEquals(List.of(90, 80), competitionRanksOf(history));
  }

  // Старты прошлого года входят в окно наравне со стартами текущего года: 2025 (Ri 70) идёт раньше FIRST (Ri 90).
  // Окно из трёх стартов хранит два предыдущих, поэтому оба берутся.
  @Test
  void previousYearStartsAreIncludedInWindow() throws IOException {
    writeStart(yearFolder("2025"), LAST_YEAR_FINAL, entry("p1", 70, 70));
    Path yearFolder = yearFolder("2026");
    writeStart(yearFolder, FIRST, entry("p1", 100, 90));
    Path current = startFolder(yearFolder, CURRENT);

    RatingHistory history = threeStartWindow.load(current, RatingSeries.FOREST);

    assertEquals(List.of(70, 90), competitionRanksOf(history));
  }

  // Папка прошлого года названа только датой, без суффикса («20250928»), как в реальном архиве: её ранг тоже входит в окно.
  @Test
  void previousYearStartFolderNamedOnlyByDateIsIncluded() throws IOException {
    writeRating(Files.createDirectories(yearFolder("2025").resolve("20250928")), entry("p1", 70, 70));
    Path current = startFolder(yearFolder("2026"), CURRENT);

    RatingHistory history = threeStartWindow.load(current, RatingSeries.FOREST);

    assertEquals(List.of(70), competitionRanksOf(history));
    assertEquals("20250928_ранг.xlsx", history.latestRatingFile().getFileName().toString());
  }

  // Окно из трёх стартов заполнено стартами 2026 года (SECOND Ri 90, FIRST Ri 80): старт 2025 года выпадает.
  @Test
  void previousYearStartIsDroppedWhenWindowIsFull() throws IOException {
    writeStart(yearFolder("2025"), LAST_YEAR_FINAL, entry("p1", 70, 70));
    Path yearFolder = yearFolder("2026");
    writeStart(yearFolder, FIRST, entry("p1", 100, 80));
    writeStart(yearFolder, SECOND, entry("p1", 90, 90));
    Path current = startFolder(yearFolder, CURRENT);

    RatingHistory history = threeStartWindow.load(current, RatingSeries.FOREST);

    assertEquals(List.of(80, 90), competitionRanksOf(history));
  }

  // Первый старт 2026 года: предыдущих стартов нет в текущем году, история берётся из папки 2025 года.
  // Папка 2025 года содержит только файл ранга (без протокола), как в реальном архиве.
  @Test
  void firstStartOfSeasonUsesRatingFileOfPreviousYear() throws IOException {
    writeRating(Files.createDirectories(yearFolder("2025").resolve(LAST_YEAR_FINAL)), entry("p1", 70, 70));
    Path current = startFolder(yearFolder("2026"), CURRENT);

    RatingHistory history = threeStartWindow.load(current, RatingSeries.FOREST);

    assertEquals(List.of(70), competitionRanksOf(history));
    assertEquals(0, new BigDecimal("70.00").compareTo(history.latestRating().entries().get(0).currentRank()));
    assertEquals("20250928_ранг.xlsx", history.latestRatingFile().getFileName().toString());
  }

  // Без предыдущих стартов ни в этом, ни в прошлом году история пуста, latestRating пуст, файла предыдущего ранга нет.
  @Test
  void noPreviousStartsGiveEmptyHistory() throws IOException {
    Path current = startFolder(yearFolder("2026"), CURRENT);

    RatingHistory history = threeStartWindow.load(current, RatingSeries.FOREST);

    assertTrue(history.starts().isEmpty());
    assertTrue(history.latestRating().entries().isEmpty());
    assertNull(history.latestRatingFile());
  }

  // Папка без протокола и без файла ранга не считается стартом.
  @Test
  void previousFolderWithoutProtocolAndRatingIsSkipped() throws IOException {
    Path yearFolder = yearFolder("2026");
    writeStart(yearFolder, FIRST, entry("p1", 100, 90));
    Files.createDirectories(yearFolder.resolve(SECOND));
    Path current = startFolder(yearFolder, CURRENT);

    RatingHistory history = new RatingHistoryLoader(10).load(current, RatingSeries.FOREST);

    assertEquals(List.of(90), competitionRanksOf(history));
  }

  // Предыдущий старт с протоколом, но без файла ранга: сначала нужно рассчитать этот старт.
  @Test
  void previousStartWithoutRatingFileIsRejectedWithRecalculationHint() throws IOException {
    Path yearFolder = yearFolder("2026");
    startFolder(yearFolder, FIRST);
    Path current = startFolder(yearFolder, CURRENT);

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> threeStartWindow.load(current, RatingSeries.FOREST));

    assertTrue(exception.getMessage().contains(FIRST), exception.getMessage());
    assertTrue(exception.getMessage().contains("Сначала рассчитайте"), exception.getMessage());
  }

  // Участник без Ri в предыдущем старте (не стартовал) — пустая ячейка, загрузчик её принимает: в окне это 0.
  @Test
  void blankCompetitionRankOfNonStarterIsAcceptedInHistory() throws IOException {
    Path yearFolder = yearFolder("2026");
    writeStart(yearFolder, FIRST, entry("p1", 100, null));
    Path current = startFolder(yearFolder, CURRENT);

    RatingHistory history = threeStartWindow.load(current, RatingSeries.FOREST);

    assertNull(history.starts().get(0).entries().get(0).competitionRank());
  }

  // Старый кэш без колонки Ri (файл создан до появления столбца) не подходит: в файле нет столбца, нужен пересчёт.
  @Test
  void startFileWithoutCompetitionRankColumnIsRejectedWithRecalculationHint() throws IOException {
    Path yearFolder = yearFolder("2026");
    Path firstFolder = startFolder(yearFolder, FIRST);
    writeLegacyRatingFile(firstFolder);
    Path current = startFolder(yearFolder, CURRENT);

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> threeStartWindow.load(current, RatingSeries.FOREST));

    assertTrue(exception.getMessage().contains("Ранг этого соревнования участника"), exception.getMessage());
    assertTrue(exception.getMessage().contains("пересчитайте"), exception.getMessage());
  }

  // Все старты окна без ранга перечисляются в одной ошибке, чтобы сразу было видно, что рассчитать.
  // Окно из четырёх стартов (три предыдущих): FIRST и SECOND без ранга, THIRD с рангом. Список идёт в порядке дат.
  @Test
  void allStartsWithoutRatingInWindowAreListedTogether() throws IOException {
    Path yearFolder = yearFolder("2026");
    startFolder(yearFolder, FIRST);
    startFolder(yearFolder, SECOND);
    writeStart(yearFolder, THIRD, entry("p1", 100, 100));
    Path current = startFolder(yearFolder, CURRENT);

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> new RatingHistoryLoader(4).load(current, RatingSeries.FOREST));

    assertTrue(exception.getMessage().contains(FIRST + ", " + SECOND), exception.getMessage());
    assertTrue(exception.getMessage().contains("Нельзя рассчитать ранг старта «" + CURRENT + "»"),
        exception.getMessage());
  }

  // Старт без ранга вне окна не мешает расчёту: окно из трёх стартов не доходит до FIRST.
  @Test
  void startWithoutRatingOutsideWindowIsIgnored() throws IOException {
    Path yearFolder = yearFolder("2026");
    startFolder(yearFolder, FIRST);
    writeStart(yearFolder, SECOND, entry("p1", 90, 90));
    writeStart(yearFolder, THIRD, entry("p1", 80, 80));
    Path current = startFolder(yearFolder, CURRENT);

    RatingHistory history = new RatingHistoryLoader(3).load(current, RatingSeries.FOREST);

    assertEquals(List.of(90, 80), competitionRanksOf(history));
  }

  // Папка текущего события без даты в имени не может быть упорядочена по времени.
  @Test
  void eventFolderWithoutDateIsRejected() throws IOException {
    Path current = Files.createDirectories(yearFolder("2026").resolve("Онежская весна"));

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> threeStartWindow.load(current, RatingSeries.FOREST));

    assertTrue(exception.getMessage().contains("дат"), exception.getMessage());
  }

  private Path yearFolder(String year) throws IOException {
    return Files.createDirectories(tempDir.resolve("FOREST").resolve(year));
  }

  // Создаёт папку старта с PDF-протоколом (содержимое не важно для загрузки истории).
  private Path startFolder(Path yearFolder, String name) throws IOException {
    Path folder = Files.createDirectories(yearFolder.resolve(name));
    Files.writeString(folder.resolve(name.substring(0, 8) + " протокол.pdf"), "", StandardCharsets.UTF_8);
    return folder;
  }

  // Старт с протоколом и файлом ранга, рассчитанного по переданным записям.
  private void writeStart(Path yearFolder, String name, RatingEntry... entries) throws IOException {
    writeRating(startFolder(yearFolder, name), entries);
  }

  // Файл ранга без столбца «Ранг этого соревнования участника» (как до его появления): только строка p1 с текущим рангом.
  private static void writeLegacyRatingFile(Path folder) throws IOException {
    List<String> headers = List.of(RatingColumn.PARTICIPANT_ID.title(), RatingColumn.LAST_NAME.title(),
        RatingColumn.FIRST_NAME.title(), RatingColumn.BIRTH_YEAR.title(), RatingColumn.TEAM.title(),
        RatingColumn.GROUP.title(), RatingColumn.RANK.title());
    try (XSSFWorkbook workbook = new XSSFWorkbook()) {
      Sheet male = workbook.createSheet("Мужчины");
      Row header = male.createRow(0);
      for (int column = 0; column < headers.size(); column++) {
        header.createCell(column).setCellValue(headers.get(column));
      }
      Row data = male.createRow(1);
      data.createCell(0).setCellValue("p1");
      data.createCell(1).setCellValue("Фамилия");
      data.createCell(2).setCellValue("Имя");
      data.createCell(3).setCellValue(2010);
      data.createCell(4).setCellValue("Команда");
      data.createCell(5).setCellValue("М18");
      data.createCell(6).setCellValue(100);
      workbook.createSheet("Женщины");
      Row series = workbook.createSheet("Метаданные").createRow(0);
      series.createCell(0).setCellValue("Зачёт");
      series.createCell(1).setCellValue(RatingSeries.FOREST.name());
      try (OutputStream out = Files.newOutputStream(EventFolders.ratingFileOf(folder))) {
        workbook.write(out);
      }
    }
  }

  private void writeRating(Path folder, RatingEntry... entries) {
    RatingSheets rating = RatingSheets.of(RatingSeries.FOREST, List.of(entries));
    new RatingExcelGeneratorService().generateRatingFile(new RatingFileRequest(
        rating, RatingSheets.of(RatingSeries.FOREST, List.of()), folder, null,
        folder.resolve("протокол.pdf")));
  }

  private static RatingEntry entry(String id, int currentRank, Integer competitionRank) {
    return new RatingEntry(id, "Имя", "Фамилия", 2010, "Команда", AgeGenderGroup.M18,
        new BigDecimal(currentRank).setScale(2),
        competitionRank == null ? null : new BigDecimal(competitionRank).setScale(2));
  }

  private static List<Integer> competitionRanksOf(RatingHistory history) {
    return history.starts().stream()
        .map(sheets -> sheets.entries().get(0).competitionRank().intValue())
        .toList();
  }
}
