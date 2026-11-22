package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
import ru.fsork.dto.RatingCalculationParams;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.StartType;

class RatingCalculationServiceTest {

  private static final String EVENT_FOLDER = "FOREST/2026/20260502_Онежская_весна_классика";
  private static final String PROTOCOL = EVENT_FOLDER + "/20260502 Онежская весна классика.pdf";
  private static final String RATING_FILE_NAME = "20260502_ранг.xlsx";

  // Синтетический протокол (вымышленные фамилии): Ж10 — Алексеева 1 место и Белова 2 место финишировали, Смирнова н/с;
  // Ж16 — Куликова финишировала; М12 — Васильев финишировал, Громов снят; М21 — Жуков финишировал.
  // Финишировали пятеро: 3 женщины (Алексеева, Белова, Куликова) и 2 мужчины (Васильев, Жуков).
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
  private static final int FINISHERS_IN_PROTOCOL = 5;

  @TempDir
  Path resources;

  private RatingCalculationService service;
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
  void createEventFolderAndCollectLogMessages() throws IOException {
    Files.createDirectories(resources.resolve(EVENT_FOLDER));
    service = new RatingCalculationService(resources, new ProtocolParserService(path -> SYNTHETIC_TEXT));
    Logger.getLogger(RatingCalculationService.class.getName()).addHandler(logCollector);
  }

  @AfterEach
  void stopCollectingLogMessages() {
    Logger.getLogger(RatingCalculationService.class.getName()).removeHandler(logCollector);
  }

  // Первый расчёт: предыдущего ранга нет, поэтому ТР_стар = 0 у всех. Каждый финишировавший получает ТР_нов = α × Ri,
  // а затем ранг пола нормализуется так, что лидер имеет 100,00. Все финишировавшие попадают в файл с уникальными id.
  @Test
  void firstRatingWritesEveryFinisherWithUniqueIdAndLeaderAtHundred() {
    Path file = service.calculate(params(null));

    assertEquals(resources.resolve(EVENT_FOLDER).resolve(RATING_FILE_NAME), file);
    RatingSheets rating = excelParser.parse(file, RatingSeries.FOREST);
    assertEquals(FINISHERS_IN_PROTOCOL, rating.entries().size());
    assertEquals(rating.entries().size(), idsOf(rating).size(), "Id участников в ранге должны быть уникальны");
    assertLeaderAtHundred(rating.male());
    assertLeaderAtHundred(rating.female());
  }

  // Второй расчёт по тому же протоколу с предыдущим рангом: участники уже известны по фамилии, имени и году рождения,
  // поэтому их id сохраняются, а новые не появляются. Набор id совпадает с предыдущим рангом.
  @Test
  void nextRatingKeepsIdsOfParticipantsFromPreviousRating() throws IOException {
    Path output = service.calculate(params(null));
    Path previous = Files.copy(output, resources.resolve("previous.xlsx"));
    Set<String> previousIds = idsOf(excelParser.parse(previous, RatingSeries.FOREST));

    service.calculate(params(previous));

    RatingSheets current = excelParser.parse(output, RatingSeries.FOREST);
    assertEquals(previousIds, idsOf(current));
    assertEquals(previousIds.size(), current.entries().size());
  }

  // Путь к предыдущему рангу задаётся относительно каталога ресурсов (как и путь к протоколу), здесь — подпапка previous-ratings.
  // Все участники уже есть в предыдущем ранге, поэтому новых участников 0.
  @Test
  void previousRatingPathIsRelativeToResourcesDirectory() throws IOException {
    Path output = service.calculate(params(null));
    Path folder = Files.createDirectories(resources.resolve("previous-ratings"));
    Files.copy(output, folder.resolve("previous.xlsx"), StandardCopyOption.REPLACE_EXISTING);
    messages.clear();

    service.calculate(params(Path.of("previous-ratings", "previous.xlsx")));

    assertTrue(messages.contains("Добавлено в ранг новых участников: 0"), messages.toString());
  }

  // Протокол не найден в ресурсах: ошибка должна быть понятной и на русском языке.
  // Используется реальный источник текста, который ищет файл в classpath и не находит несуществующий путь.
  @Test
  void missingProtocolIsReportedWithRussianMessage() {
    RatingCalculationService realService = new RatingCalculationService(resources);
    RatingCalculationParams missing = new RatingCalculationParams(CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST,
        StartType.SEPARATE, "FOREST/2026/20260101_Нет_такого/20260101 Нет такого.pdf", null);

    ProtocolException exception = assertThrows(ProtocolException.class, () -> realService.calculate(missing));

    assertTrue(exception.getMessage().contains("не найден"), exception.getMessage());
  }

  // Предыдущий ранг относится к зачёту FOREST, а расчёт задан для PARK: такой ранг нельзя использовать.
  @Test
  void previousRatingOfAnotherSeriesIsRejected() throws IOException {
    Path previous = Files.copy(service.calculate(params(null)), resources.resolve("previous.xlsx"));
    RatingCalculationParams parkParams = new RatingCalculationParams(CompetitionLevel.ONEGO_SPRING,
        RatingSeries.PARK, StartType.SEPARATE, PROTOCOL, previous);

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.calculate(parkParams));

    assertTrue(exception.getMessage().contains("FOREST"), exception.getMessage());
  }

  // Первый расчёт: в ранг добавлены все финишировавшие как новые участники (5). Повторный расчёт с предыдущим рангом:
  // новых участников в ранге нет.
  @Test
  void logReportsHowManyNewParticipantsWereAddedToRating() throws IOException {
    Path output = service.calculate(params(null));
    assertTrue(messages.contains("Добавлено в ранг новых участников: " + FINISHERS_IN_PROTOCOL), messages.toString());
    Path previous = Files.copy(output, resources.resolve("previous.xlsx"));
    messages.clear();

    service.calculate(params(previous));

    assertTrue(messages.contains("Добавлено в ранг новых участников: 0"), messages.toString());
  }

  private static RatingCalculationParams params(Path previousRatingFile) {
    return new RatingCalculationParams(CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE,
        PROTOCOL, previousRatingFile);
  }

  private static void assertLeaderAtHundred(RatingSheet sheet) {
    BigDecimal leader = sheet.entries().stream()
        .map(RatingEntry::currentRank)
        .max(BigDecimal::compareTo)
        .orElseThrow();
    assertEquals(0, new BigDecimal("100.00").compareTo(leader), "Лидер листа должен иметь 100,00, а получен " + leader);
  }

  private static Set<String> idsOf(RatingSheets rating) {
    return Stream.concat(rating.male().entries().stream(), rating.female().entries().stream())
        .map(RatingEntry::participantId)
        .collect(Collectors.toSet());
  }
}
