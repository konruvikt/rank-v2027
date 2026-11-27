package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;

class RatingCalculationServiceTest {

  private static final String FIRST_START = "20260502_Онежская_весна_классика";
  private static final String SECOND_START = "20260516_Второй_старт";
  private static final String PREVIOUS_YEAR_START = "20250928_Осенний_старт";
  private static final String FIRST_RATING_FILE = "20260502_ранг.xlsx";
  private static final String PREVIOUS_YEAR_RATING_FILE = "20250928_ранг.xlsx";
  private static final int RATED_PARTICIPANTS = 5;

  // Синтетический протокол (вымышленные фамилии): Ж10 — Алексеева 1 место и Белова 2 место финишировали, Смирнова н/с;
  // Ж16 — Куликова финишировала; М12 — Васильев финишировал, Громов снят; М21 — Жуков финишировал.
  // Ж16 и М21 — одиночные финишёры без предыдущего ранга: их Ri = ранг по умолчанию группы (Ж16 → 55, М21 → 85).
  // В ранг попадают пять участников: Алексеева, Белова (Ж10), Куликова (Ж16), Васильев (М12, стартовало двое — Ri по формуле)
  // и Жуков (М21).
  private static final String SYNTHETIC_TEXT = """
      Онежская весна 2026 - Кросс - классика (0830021811Я) -
      02.05.2026
      Ж10RR
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      1 Алексеева Вера 2016 1ю Лидер 835 00:15:30 1 40
      2 Белова Дарья 2016 2р Истоки 836 00:16:10 2 +0:40 38
      12 Смирнова Ксения 2016 Истоки 830 н/с
      13 РЕРЕЗВ 733 н/с
      Ж16
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      1 Куликова Милана 2010 кмс Istoc 414 00:20:00 1 40
      М12RT
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      1 Васильев Илья 2014 кмс Лидер 712 00:14:00 1 40
      2 Громов Пётр 2014 1р Истоки 713 снят
      М20
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      М21
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      1 Жуков Антон 2005 мс Лидер 117 00:35:35 1 40
      """;

  @TempDir
  Path root;

  private final RatingExcelParserService excelParser = new RatingExcelParserService();
  private final RatingCalculationService service = new RatingCalculationService(
      new ProtocolParserService(filePath -> SYNTHETIC_TEXT));

  // Первый старт сезона: предыдущего ранга нет, поэтому каждый участник группы с двумя и более стартовавшими имеет один старт
  // в окне с коэффициентом 1.0, и сырой ТР = Ri × 1.0 × (1 лучший старт из 1) = Ri. Затем ТР нормируется: лидер получает 100,
  // остальные — Ri × 100 / Ri_лидера. Ri участников ненулевой, id участников уникальны,
  // файл называется по дате папки старта.
  @Test
  void firstStartWritesRatingFileNamedByEventDateWithUniqueIds() throws IOException {
    Path eventFolder = startFolder("FOREST", "2026", FIRST_START);

    Path file = service.calculateRating(eventFolder);

    assertEquals(eventFolder.resolve(FIRST_RATING_FILE), file);
    RatingSheets rating = excelParser.parse(file, RatingSeries.FOREST);
    List<RatingEntry> entries = rating.entries();
    assertEquals(RATED_PARTICIPANTS, entries.size());
    assertEquals(RATED_PARTICIPANTS, idsOf(rating).size(), "Id участников в ранге должны быть уникальны");
    entries.forEach(entry -> {
      assertNotNull(entry.competitionRank(), "Ri должен быть записан в файл: " + entry.lastName());
      assertTrue(entry.competitionRank().signum() > 0, "Ri финишёра должен быть положительным: " + entry.lastName());
    });
    for (Gender gender : List.of(Gender.MALE, Gender.FEMALE)) {
      List<RatingEntry> sheetEntries = rating.sheetOf(gender).entries();
      BigDecimal leaderRi = sheetEntries.stream().map(RatingEntry::competitionRank).max(BigDecimal::compareTo)
          .orElseThrow();
      sheetEntries.forEach(entry -> {
        BigDecimal expectedRank = entry.competitionRank().multiply(new BigDecimal("100"))
            .divide(leaderRi, 2, RoundingMode.HALF_UP);
        assertEquals(0, expectedRank.compareTo(entry.currentRank()),
            "ТР после нормировки по лидеру листа: " + entry.lastName());
      });
    }
  }

  // Второй старт того же сезона берёт кэш первого старта: ТР и Ri предыдущего старта из файла 20260502_ранг.xlsx.
  // Участники первого старта сохраняют id (распознаются по фамилии, имени и году рождения), новых id не появляется.
  @Test
  void secondStartKeepsIdsAndReadsPreviousStartFile() throws IOException {
    Path yearFolder = yearFolder("FOREST", "2026");
    Path first = startFolder(yearFolder, FIRST_START);
    service.calculateRating(first);
    Set<String> firstIds = idsOf(excelParser.parse(first.resolve(FIRST_RATING_FILE), RatingSeries.FOREST));
    Path second = startFolder(yearFolder, SECOND_START);

    Path file = service.calculateRating(second);

    assertEquals(second.resolve("20260516_ранг.xlsx"), file);
    RatingSheets rating = excelParser.parse(file, RatingSeries.FOREST);
    assertEquals(firstIds, idsOf(rating));
    assertEquals(FIRST_RATING_FILE, metadataOf(file, "Файл предыдущего ранга"));
  }

  // Изначальный ранг 2025 года — виртуальный старт перед первым стартом 2026: в метаданных файла 2026 указан его файл.
  @Test
  void firstStartOfSeasonUsesInitialRatingOfPreviousYear() throws IOException {
    service.calculateRating(startFolder("FOREST", "2025", PREVIOUS_YEAR_START));
    Path firstOf2026 = startFolder("FOREST", "2026", FIRST_START);

    Path file = service.calculateRating(firstOf2026);

    assertEquals(PREVIOUS_YEAR_RATING_FILE, metadataOf(file, "Файл предыдущего ранга"));
  }

  // Папка старта без PDF-протокола: расчёт не начинается, ошибка указывает на отсутствие протокола.
  @Test
  void missingProtocolIsReportedWithRussianMessage() throws IOException {
    Path eventFolder = Files.createDirectories(yearFolder("FOREST", "2026").resolve(FIRST_START));
    Files.writeString(eventFolder.resolve("event_config.txt"), "series=FOREST\nlevel=ONEGO_SPRING\nstartType=SEPARATE\n");

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.calculateRating(eventFolder));

    assertTrue(exception.getMessage().contains("PDF"), exception.getMessage());
  }

  // Без event_config.txt параметры старта неизвестны: ошибка называет файл.
  @Test
  void missingEventConfigIsReportedWithRussianMessage() throws IOException {
    Path eventFolder = startFolder("FOREST", "2026", FIRST_START);
    Files.delete(eventFolder.resolve("event_config.txt"));

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.calculateRating(eventFolder));

    assertTrue(exception.getMessage().contains("event_config.txt"), exception.getMessage());
  }

  // Предыдущий старт есть с протоколом, но не рассчитан: без его файла ранга расчёт текущего старта невозможен.
  @Test
  void previousStartWithoutRatingFileIsRejectedWithRecalculationHint() throws IOException {
    Path yearFolder = yearFolder("FOREST", "2026");
    startFolder(yearFolder, FIRST_START);
    Path second = startFolder(yearFolder, SECOND_START);

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> service.calculateRating(second));

    assertTrue(exception.getMessage().contains("Сначала рассчитайте"), exception.getMessage());
  }

  // Старт 20260502 нельзя пересчитать, когда позже в том же году уже есть старт 20260516 (с протоколом):
  // пересчёт сдвинул бы ранги, от которых зависит 20260516. Ошибка называет оба старта.
  @Test
  void startCannotBeRecalculatedWhenLaterStartOfSameYearExists() throws IOException {
    Path yearFolder = yearFolder("FOREST", "2026");
    Path first = startFolder(yearFolder, FIRST_START);
    startFolder(yearFolder, SECOND_START);

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> service.calculateRating(first));

    assertTrue(exception.getMessage().contains(FIRST_START), exception.getMessage());
    assertTrue(exception.getMessage().contains(SECOND_START), exception.getMessage());
    assertTrue(exception.getMessage().contains("последний старт"), exception.getMessage());
    assertTrue(Files.notExists(first.resolve(FIRST_RATING_FILE)));
  }

  // Год 2026 нельзя пересчитать, когда в папке FOREST уже есть 2027: изменения 2026 повлияли бы на уже рассчитанный 2027.
  @Test
  void startCannotBeRecalculatedWhenLaterYearExists() throws IOException {
    Path first = startFolder("FOREST", "2026", FIRST_START);
    Files.createDirectories(root.resolve("FOREST").resolve("2027"));

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> service.calculateRating(first));

    assertTrue(exception.getMessage().contains("2027"), exception.getMessage());
    assertTrue(exception.getMessage().contains("последний год"), exception.getMessage());
    assertTrue(Files.notExists(first.resolve(FIRST_RATING_FILE)));
  }

  private Path yearFolder(String series, String year) throws IOException {
    return Files.createDirectories(root.resolve(series).resolve(year));
  }

  private Path startFolder(String series, String year, String name) throws IOException {
    return startFolder(yearFolder(series, year), name);
  }

  // Папка старта с event_config.txt и PDF-протоколом; дата в имени протокола совпадает с датой папки.
  private Path startFolder(Path yearFolder, String name) throws IOException {
    Path eventFolder = Files.createDirectories(yearFolder.resolve(name));
    String date = name.substring(0, 8);
    Files.writeString(eventFolder.resolve("event_config.txt"),
        "series=FOREST\nlevel=ONEGO_SPRING\nstartType=SEPARATE\n");
    Files.writeString(eventFolder.resolve(date + " протокол.pdf"), "");
    return eventFolder;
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
