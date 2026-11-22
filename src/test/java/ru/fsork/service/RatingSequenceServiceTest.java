package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.SeasonStart;
import ru.fsork.dto.StartSettings;
import ru.fsork.dto.StartType;
import ru.fsork.dto.YearSequenceParams;

class RatingSequenceServiceTest {

  private static final String YEAR_FOLDER = "FOREST/2026";
  private static final String FIRST_START = "20260502_Первая";
  private static final String SECOND_START = "20260503_Вторая";
  private static final String FIRST_RATING = "20260502_ранг.xlsx";
  private static final String SECOND_RATING = "20260503_ранг.xlsx";
  private static final StartSettings SETTINGS = new StartSettings(CompetitionLevel.ONEGO_SPRING, StartType.SEPARATE);

  // Синтетический протокол (вымышленные фамилии): Ж10 — Алексеева 1 место и Белова 2 место; М21 — Жуков 1 место.
  // Финишировали трое, поэтому в каждом ранге по три участника с уникальными id.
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
  Path resources;

  private RatingSequenceService service;
  private final RatingExcelParserService excelParser = new RatingExcelParserService();
  private final List<String> messages = new ArrayList<>();
  private final Handler logCollector = new Handler() {
    @Override
    public void publish(LogRecord record) {
      messages.add(record.getMessage());
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
    }
  };

  @BeforeEach
  void createTwoStartsAndCollectLogMessages() throws IOException {
    createStart(FIRST_START);
    createStart(SECOND_START);
    RatingCalculationService calculation = new RatingCalculationService(resources,
        new ProtocolParserService(path -> SYNTHETIC_TEXT));
    service = new RatingSequenceService(resources, calculation);
    Logger.getLogger("ru.fsork").addHandler(logCollector);
  }

  @AfterEach
  void stopCollectingLogMessages() {
    Logger.getLogger("ru.fsork").removeHandler(logCollector);
  }

  // Старты берутся из папок года по дате в начале имени папки, а не по порядку в файловой системе. Папка без даты
  // и папка без протокола пропускаются.
  @Test
  void startsAreOrderedByDateFromFolderNameAndFoldersWithoutProtocolAreSkipped() throws IOException {
    createStart("20260420_Самая_ранняя");
    createStart("Без_даты");
    Files.createDirectories(resources.resolve(YEAR_FOLDER).resolve("20260601_Без_протокола"));

    List<String> names = service.startsOf(params(null)).stream().map(SeasonStart::folderName).toList();

    assertEquals(List.of("20260420_Самая_ранняя", FIRST_START, SECOND_START), names);
  }

  // Первый старт считается без предыдущего ранга (ТР_стар = 0). Второй старт считается от ранга первого: в логе
  // видно, что предыдущим рангом назван файл первого старта. Три участника переходят из старта в старт с теми же id.
  @Test
  void eachStartIsCalculatedFromRatingOfPreviousStartInChronologicalOrder() {
    List<Path> files = service.calculate(params(null), start -> SETTINGS);

    assertEquals(List.of(
        resources.resolve(YEAR_FOLDER).resolve(FIRST_START).resolve(FIRST_RATING),
        resources.resolve(YEAR_FOLDER).resolve(SECOND_START).resolve(SECOND_RATING)), files);
    assertTrue(messages.contains("Предыдущий ранг не указан: будет рассчитан первый ранг зачёта «Лесной»"),
        messages.toString());
    assertTrue(messages.contains("Читаю предыдущий ранг «" + FIRST_RATING + "»"), messages.toString());
    Set<String> firstIds = idsOf(excelParser.parse(files.get(0), RatingSeries.FOREST));
    Set<String> secondIds = idsOf(excelParser.parse(files.get(1), RatingSeries.FOREST));
    assertEquals(3, firstIds.size());
    assertEquals(firstIds, secondIds);
  }

  // Настройки (уровень и тип старта) запрашиваются для каждого старта по очереди, в хронологическом порядке.
  @Test
  void startSettingsAreRequestedForEachStartInChronologicalOrder() {
    List<String> asked = new ArrayList<>();

    service.calculate(params(null), start -> {
      asked.add(start.folderName());
      return SETTINGS;
    });

    assertEquals(List.of(FIRST_START, SECOND_START), asked);
  }

  // Предыдущий ранг, указанный пользователем, используется для первого старта. Путь задан относительно каталога ресурсов.
  @Test
  void previousRatingGivenByUserIsUsedForFirstStart() throws IOException {
    Path previous = Files.copy(service.calculate(params(null), start -> SETTINGS).get(1),
        resources.resolve("previous.xlsx"));
    messages.clear();

    service.calculate(params(Path.of("previous.xlsx")), start -> SETTINGS);

    assertTrue(messages.contains("Читаю предыдущий ранг «" + previous.getFileName() + "»"), messages.toString());
  }

  // Года в ресурсах нет: ошибка понятна и на русском языке.
  @Test
  void missingYearFolderIsReportedInRussian() {
    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.startsOf(new YearSequenceParams(2030, RatingSeries.FOREST, null)));

    assertTrue(exception.getMessage().contains("за 2030 год не найдена"), exception.getMessage());
  }

  // В папке года есть только папки без протоколов: расчёт не из чего вести, сообщаем об этом.
  @Test
  void yearWithoutProtocolsIsReportedInRussian() throws IOException {
    Files.createDirectories(resources.resolve("FOREST").resolve("2025").resolve("20250928_Без_протокола"));

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> service.startsOf(new YearSequenceParams(2025, RatingSeries.FOREST, null)));

    assertTrue(exception.getMessage().contains("не найдено ни одного протокола"), exception.getMessage());
  }

  // В папке старта должен быть ровно один PDF-протокол: иначе непонятно, какой из них читать.
  @Test
  void startFolderWithSeveralProtocolsIsReportedInRussian() throws IOException {
    Files.createFile(resources.resolve(YEAR_FOLDER).resolve(FIRST_START).resolve("второй.pdf"));

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> service.startsOf(params(null)));

    assertTrue(exception.getMessage().contains("должен быть один PDF-протокол"), exception.getMessage());
  }

  private void createStart(String folderName) throws IOException {
    Path folder = Files.createDirectories(resources.resolve(YEAR_FOLDER).resolve(folderName));
    Files.createFile(folder.resolve(folderName.replace('_', ' ') + ".pdf"));
  }

  private static YearSequenceParams params(Path previousRatingFile) {
    return new YearSequenceParams(2026, RatingSeries.FOREST, previousRatingFile);
  }

  private static Set<String> idsOf(RatingSheets rating) {
    return Stream.concat(rating.male().entries().stream(), rating.female().entries().stream())
        .map(RatingEntry::participantId)
        .collect(Collectors.toSet());
  }
}
