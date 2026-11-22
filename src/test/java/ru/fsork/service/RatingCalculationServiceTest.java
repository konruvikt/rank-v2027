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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.RatingCalculationParams;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.StartType;

class RatingCalculationServiceTest {

  // Выходной каталог строится под каталогом ресурсов: протокол читается из classpath, а ранг пишется рядом с ним в папку соревнования.
  private static final Path RESOURCES = Path.of("target", "rating-calculation-test-resources");
  private static final String EVENT_FOLDER = "FOREST/2026/20260502_Онежская_весна_классика";
  private static final String PROTOCOL = EVENT_FOLDER + "/20260502 Онежская весна классика.pdf";
  private static final Path OUTPUT = RESOURCES.resolve(EVENT_FOLDER).resolve("20260502_ранг.xlsx");

  private final RatingCalculationService service = new RatingCalculationService(RESOURCES);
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

  @TempDir
  Path tempDir;

  @BeforeAll
  static void createEventFolder() throws IOException {
    Files.createDirectories(RESOURCES.resolve(EVENT_FOLDER));
  }

  @BeforeEach
  void collectLogMessages() {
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

    assertEquals(OUTPUT, file);
    RatingSheets rating = excelParser.parse(file, RatingSeries.FOREST);
    assertEquals(finishersInProtocol(), rating.entries().size());
    assertEquals(rating.entries().size(), idsOf(rating).size(), "Id участников в ранге должны быть уникальны");
    assertLeaderAtHundred(rating.male());
    assertLeaderAtHundred(rating.female());
  }

  // Второй расчёт по тому же протоколу с предыдущим рангом: участники уже известны по фамилии, имени и году рождения,
  // поэтому их id сохраняются, а новые не появляются. Набор id совпадает с предыдущим рангом.
  @Test
  void nextRatingKeepsIdsOfParticipantsFromPreviousRating() throws IOException {
    service.calculate(params(null));
    Path previous = Files.copy(OUTPUT, tempDir.resolve("previous.xlsx"));
    Set<String> previousIds = idsOf(excelParser.parse(previous, RatingSeries.FOREST));

    service.calculate(params(previous));

    RatingSheets current = excelParser.parse(OUTPUT, RatingSeries.FOREST);
    assertEquals(previousIds, idsOf(current));
    assertEquals(previousIds.size(), current.entries().size());
  }

  // Предыдущий ранг задан относительно src\main\resources, как и протокол: здесь он лежит в подпапке ресурсов.
  // Так как в ранге нет новых участников относительно предыдущего, в логе будет 0.
  @Test
  void previousRatingPathIsRelativeToResourcesDirectory() throws IOException {
    service.calculate(params(null));
    Path folder = RESOURCES.resolve("previous-ratings");
    Files.createDirectories(folder);
    Files.copy(OUTPUT, folder.resolve("previous.xlsx"), StandardCopyOption.REPLACE_EXISTING);
    messages.clear();

    service.calculate(params(Path.of("previous-ratings", "previous.xlsx")));

    assertTrue(messages.contains("Добавлено в ранг новых участников: 0"), messages.toString());
  }

  // Протокол не найден в ресурсах: ошибка должна быть понятной и на русском языке.
  @Test
  void missingProtocolIsReportedWithRussianMessage() {
    RatingCalculationParams missing = new RatingCalculationParams(CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST,
        StartType.SEPARATE, "FOREST/2026/20260101_Нет_такого/20260101 Нет такого.pdf", null);

    ProtocolException exception = assertThrows(ProtocolException.class, () -> service.calculate(missing));

    assertTrue(exception.getMessage().contains("не найден"), exception.getMessage());
  }

  // Предыдущий ранг относится к зачёту FOREST, а расчёт задан для PARK: такой ранг нельзя использовать.
  @Test
  void previousRatingOfAnotherSeriesIsRejected() throws IOException {
    service.calculate(params(null));
    Path previous = Files.copy(OUTPUT, tempDir.resolve("previous.xlsx"));
    RatingCalculationParams parkParams = new RatingCalculationParams(CompetitionLevel.ONEGO_SPRING,
        RatingSeries.PARK, StartType.SEPARATE, PROTOCOL, previous);

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> service.calculate(parkParams));

    assertTrue(exception.getMessage().contains("FOREST"), exception.getMessage());
  }

  // Первый расчёт: в ранг добавлены все финишировавшие как новые участники. Повторный расчёт с предыдущим рангом:
  // новых участников в ранге нет.
  @Test
  void logReportsHowManyNewParticipantsWereAddedToRating() throws IOException {
    service.calculate(params(null));
    assertTrue(messages.contains("Добавлено в ранг новых участников: " + finishersInProtocol()), messages.toString());
    Path previous = Files.copy(OUTPUT, tempDir.resolve("previous.xlsx"));
    messages.clear();

    service.calculate(params(previous));

    assertTrue(messages.contains("Добавлено в ранг новых участников: 0"), messages.toString());
  }

  private static RatingCalculationParams params(Path previousRatingFile) {
    return new RatingCalculationParams(CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE,
        PROTOCOL, previousRatingFile);
  }

  // Количество финишировавших в протоколе — ожидаемое число записей в ранге (не финишировавшие в ранг не попадают).
  private static long finishersInProtocol() {
    CompetitionProtocol protocol = new ProtocolParserService().parse(PROTOCOL, CompetitionLevel.ONEGO_SPRING,
        RatingSeries.FOREST, StartType.SEPARATE, RatingSheets.of(RatingSeries.FOREST, List.of()));
    return protocol.groupResults().stream()
        .flatMap(group -> group.participants().stream())
        .filter(ParticipantResult::hasResult)
        .count();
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
