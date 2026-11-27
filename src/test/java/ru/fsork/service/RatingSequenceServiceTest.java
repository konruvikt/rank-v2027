package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;

class RatingSequenceServiceTest {

  private static final String FIRST_START = "20260502_Первая";
  private static final String SECOND_START = "20260503_Вторая";
  private static final String FIRST_RATING = "20260502_ранг.xlsx";
  private static final String SECOND_RATING = "20260503_ранг.xlsx";

  // Синтетический протокол (вымышленные фамилии): Ж10 — Алексеева 1 место и Белова 2 место; М21 — Жуков 1 место.
  // Жуков финишировал один в группе М21: без предыдущего ранга его Ri = ранг по умолчанию М21 = 85,00 (README 4, пункт 3),
  // он попадает в ранг. В ранге три участника с уникальными id: две участницы Ж10 и Жуков.
  private static final String SYNTHETIC_TEXT = """
      Онежская весна 2026 - Кросс - классика (0830021811Я) -
      02.05.2026
      Ж10RR
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      1 Алексеева Вера 2016 1ю Лидер 835 00:15:30 1 40
      2 Белова Дарья 2016 2р Истоки 836 00:16:10 2 +0:40 38
      М21
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      1 Жуков Антон 2005 мс Лидер 117 00:35:35 1 40
      """;

  @TempDir
  Path root;

  private Path yearFolder;
  private RatingSequenceService service;

  @BeforeEach
  void createTwoStartsOfYear() throws IOException {
    yearFolder = Files.createDirectories(root.resolve("FOREST").resolve("2026"));
    createStart(FIRST_START);
    createStart(SECOND_START);
    service = new RatingSequenceService(new RatingCalculationService(new ProtocolParserService(path -> SYNTHETIC_TEXT)));
  }

  // Старты берутся из папок года по дате в начале имени папки, а не по порядку в файловой системе. Папка без даты
  // и папка без протокола пропускаются.
  @Test
  void startsAreOrderedByDateFromFolderNameAndFoldersWithoutProtocolAreSkipped() throws IOException {
    createStart("20260420_Самая_ранняя");
    createStart("Без_даты");
    Files.createDirectories(yearFolder.resolve("20260601_Без_протокола"));

    List<String> names = service.eventFoldersOf(yearFolder).stream()
        .map(folder -> folder.getFileName().toString())
        .toList();

    assertEquals(List.of("20260420_Самая_ранняя", FIRST_START, SECOND_START), names);
  }

  // Первый старт считается без предыдущего ранга. Второй старт считается от ранга первого: в его метаданных
  // предыдущим рангом назван файл первого старта. Две участницы переходят из старта в старт с теми же id.
  @Test
  void eachStartIsCalculatedFromRatingOfPreviousStartInChronologicalOrder() throws IOException {
    List<Path> files = service.calculate(yearFolder);

    assertEquals(List.of(
        yearFolder.resolve(FIRST_START).resolve(FIRST_RATING),
        yearFolder.resolve(SECOND_START).resolve(SECOND_RATING)), files);
    assertEquals(FIRST_RATING, metadataOf(files.get(1), "Файл предыдущего ранга"));
    Set<String> firstIds = idsOf(new RatingExcelParserService().parse(files.get(0), RatingSeries.FOREST));
    Set<String> secondIds = idsOf(new RatingExcelParserService().parse(files.get(1), RatingSeries.FOREST));
    assertEquals(3, firstIds.size());
    assertEquals(firstIds, secondIds);
  }

  // Папки года нет: ошибка называет путь и сообщает по-русски.
  @Test
  void missingYearFolderIsReportedInRussian() {
    Path missing = root.resolve("FOREST").resolve("2030");

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.calculate(missing));

    assertTrue(exception.getMessage().contains("не найдена"), exception.getMessage());
  }

  // В папке года есть только папки без протоколов: расчёт не из чего вести, сообщаем об этом.
  @Test
  void yearWithoutProtocolsIsReportedInRussian() throws IOException {
    Path emptyYear = Files.createDirectories(root.resolve("FOREST").resolve("2030"));
    Files.createDirectories(emptyYear.resolve("20301001_Без_протокола"));

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> service.calculate(emptyYear));

    assertTrue(exception.getMessage().contains("не найдено ни одного протокола"), exception.getMessage());
  }

  // В папке старта должен быть ровно один PDF-протокол: иначе непонятно, какой из них читать.
  // Ошибка возникает до расчёта первого старта, поэтому ни один ранг не записывается.
  @Test
  void startFolderWithSeveralProtocolsIsReportedBeforeAnyCalculation() throws IOException {
    Files.createFile(yearFolder.resolve(FIRST_START).resolve("второй.pdf"));

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> service.calculate(yearFolder));

    assertTrue(exception.getMessage().contains("должен быть один PDF-протокол"), exception.getMessage());
    assertTrue(Files.notExists(yearFolder.resolve(FIRST_START).resolve(FIRST_RATING)));
  }

  // Год 2026 нельзя пересчитать последовательно, если в FOREST уже есть папка 2027: ни один ранг не записывается.
  @Test
  void yearCannotBeCalculatedWhenLaterYearExists() throws IOException {
    Files.createDirectories(root.resolve("FOREST").resolve("2027"));

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> service.calculate(yearFolder));

    assertTrue(exception.getMessage().contains("2027"), exception.getMessage());
    assertTrue(Files.notExists(yearFolder.resolve(FIRST_START).resolve(FIRST_RATING)));
  }

  private void createStart(String folderName) throws IOException {
    Path folder = Files.createDirectories(yearFolder.resolve(folderName));
    Files.writeString(folder.resolve("event_config.txt"), "series=FOREST\nlevel=ONEGO_SPRING\nstartType=SEPARATE\n");
    Files.writeString(folder.resolve(folderName.replace('_', ' ') + ".pdf"), "");
  }

  private static Set<String> idsOf(RatingSheets rating) {
    return rating.entries().stream()
        .map(RatingEntry::participantId)
        .collect(Collectors.toSet());
  }

  // Значение строки «метка → значение» на листе «Метаданные» записанного файла ранга.
  private static String metadataOf(Path file, String label) throws IOException {
    try (InputStream input = Files.newInputStream(file); XSSFWorkbook workbook = new XSSFWorkbook(input)) {
      Sheet sheet = workbook.getSheet("Метаданные");
      for (Row row : sheet) {
        if (row.getCell(0) != null && label.equals(row.getCell(0).getStringCellValue())) {
          return row.getCell(1).getStringCellValue();
        }
      }
    }
    throw new AssertionError("В метаданных нет строки «" + label + "»");
  }
}
