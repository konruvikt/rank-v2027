package ru.fsork.service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.EventConfig;
import ru.fsork.dto.RatingFileRequest;
import ru.fsork.dto.RatingHistory;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.WindowStart;

/**
 * Расчёт ранга одного старта: параметры из event_config.txt, история из кэшей предыдущих стартов,
 * протокол из PDF. Результат записывается в Excel-файл ранга в папке старта.
 */
public class RatingCalculationService {

  private static final Logger LOG = Logger.getLogger(RatingCalculationService.class.getName());

  private final EventConfigReader configReader = new EventConfigReader();
  private final RatingHistoryLoader historyLoader;
  private final ProtocolParserService protocolParser;
  private final ParticipantIdAssigner idAssigner = new ParticipantIdAssigner();
  private final RatingWindowCalculator windowCalculator;
  private final CurrentRankUpdateService rankUpdater;
  private final RatingExcelGeneratorService excelGenerator = new RatingExcelGeneratorService();
  private final GroupSportRankCalculator groupSportRankCalculator = new GroupSportRankCalculator();

  public RatingCalculationService() {
    this(new ProtocolParserService());
  }

  RatingCalculationService(ProtocolParserService protocolParser) {
    this.protocolParser = Objects.requireNonNull(protocolParser, "Разбор протокола не указан");
    this.historyLoader = new RatingHistoryLoader();
    this.windowCalculator = RatingWindowCalculator.fromConfig();
    this.rankUpdater = new CurrentRankUpdateService(windowCalculator);
  }

  /**
   * Рассчитывает ранг старта по его протоколу и записывает файл ранга в папку старта.
   *
   * @param eventFolder папка старта; имя начинается с даты ГГГГММДД_
   * @return путь к записанному файлу ранга
   */
  public Path calculateRating(Path eventFolder) {
    Objects.requireNonNull(eventFolder, "Папка соревнования не указана");
    Path folder = eventFolder.toAbsolutePath().normalize();
    RecalculationGuard.requireLastYear(folder.getParent());
    RecalculationGuard.requireLastStart(folder);
    return calculateStart(folder);
  }

  /**
   * Расчёт без проверки «последний старт»: последовательный расчёт года идёт по порядку дат и сам проверяет год.
   */
  Path calculateStart(Path eventFolder) {
    Path folder = eventFolder.toAbsolutePath().normalize();
    EventConfig config = configReader.read(folder);
    Path protocolFile = EventFolders.requiredProtocolOf(folder);
    RatingHistory history = historyLoader.load(folder, config.series());
    LOG.info("Читаю протокол «" + protocolFile.getFileName() + "»");
    CompetitionProtocol protocol = protocolParser.parse(protocolFile.toString(), config.level(), config.series(),
        config.startType(), history.latestRating());
    CompetitionProtocol protocolWithIds = idAssigner.assignIds(protocol);
    RatingSheets rating = rankUpdater.update(protocolWithIds, history.latestRating(), history.starts());
    List<WindowStart> windowStarts = windowStartsOf(folder, history.startNames());
    Path file = excelGenerator.generateRatingFile(new RatingFileRequest(rating, history.latestRating(), folder,
        history.latestRatingFile(), protocolFile, protocolWithIds.ignoredResults(), windowStarts,
        RatingParametersDescriber.describe(config.level(), config.startType(), windowStarts.size()),
        groupSportRankCalculator.averagesOf(protocolWithIds.groupResults()), protocolWithIds.appliedCorrections()));
    LOG.info("Ранг сохранён в файл: " + file.toAbsolutePath());
    return file;
  }

  /**
   * Старты окна от текущего к самому старому: текущий старт — позиция 0, затем предыдущие от свежего к старому.
   */
  private List<WindowStart> windowStartsOf(Path folder, List<String> previousNames) {
    List<String> newestFirst = new ArrayList<>();
    newestFirst.add(EventFolders.nameOf(folder));
    for (int index = previousNames.size() - 1; index >= 0; index--) {
      newestFirst.add(previousNames.get(index));
    }
    return IntStream.range(0, newestFirst.size())
        .mapToObj(position -> new WindowStart(newestFirst.get(position), windowCalculator.coefficientOf(position)))
        .toList();
  }
}
