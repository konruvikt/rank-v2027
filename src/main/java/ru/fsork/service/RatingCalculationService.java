package ru.fsork.service;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.RatingCalculationParams;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingFileRequest;
import ru.fsork.dto.RatingSheets;

/**
 * Полный цикл расчёта ранга: чтение предыдущего ранга и протокола, назначение id новым участникам,
 * расчёт рангов и запись Excel-файла ранга в папку соревнования.
 * Протокол читается из ресурсов, файл ранга записывается рядом с протоколом.
 */
public class RatingCalculationService {

  private static final Logger LOG = Logger.getLogger(RatingCalculationService.class.getName());
  private static final Path DEFAULT_RESOURCES_DIRECTORY = Path.of("src", "main", "resources");

  private final Path resourcesDirectory;
  private final RatingExcelParserService ratingParser = new RatingExcelParserService();
  private final ProtocolParserService protocolParser;
  private final ParticipantIdAssigner idAssigner = new ParticipantIdAssigner();
  private final CurrentRankUpdateService rankUpdater = new CurrentRankUpdateService();
  private final RatingExcelGeneratorService excelGenerator = new RatingExcelGeneratorService();

  public RatingCalculationService() {
    this(DEFAULT_RESOURCES_DIRECTORY);
  }

  RatingCalculationService(Path resourcesDirectory) {
    this(resourcesDirectory, new ProtocolParserService());
  }

  RatingCalculationService(Path resourcesDirectory, ProtocolParserService protocolParser) {
    this.resourcesDirectory = Objects.requireNonNull(resourcesDirectory, "Каталог ресурсов не указан");
    this.protocolParser = Objects.requireNonNull(protocolParser, "Разбор протокола не указан");
  }

  /**
   * Рассчитывает ранг по протоколу и записывает его в папку соревнования.
   *
   * @param params параметры расчёта, введённые пользователем
   * @return путь к записанному файлу ранга
   */
  public Path calculate(RatingCalculationParams params) {
    Objects.requireNonNull(params, "Параметры расчёта не указаны");
    Path previousRatingFile = previousRatingFileOf(params);
    RatingSheets previousRating = previousRatingOf(params, previousRatingFile);
    LOG.info("Читаю протокол «" + Path.of(params.protocolPath()).getFileName() + "»");
    CompetitionProtocol protocol = protocolParser.parse(params.protocolPath(), params.level(), params.series(),
        params.startType(), previousRating);
    LOG.info("В протоколе участников: " + participantsOf(protocol) + ", финишировало: " + finishersOf(protocol));
    CompetitionProtocol protocolWithIds = idAssigner.assignIds(protocol);
    RatingSheets rating = rankUpdater.update(protocolWithIds, previousRating);
    LOG.info("Добавлено в ранг новых участников: " + newParticipantsIn(rating, previousRating));
    LOG.info("Ранг рассчитан: мужчин " + rating.male().entries().size()
        + ", женщин " + rating.female().entries().size());
    Path protocolFile = resourcesDirectory.resolve(params.protocolPath());
    Path file = excelGenerator.generateRatingFile(new RatingFileRequest(rating, previousRating,
        protocolFile.getParent(), previousRatingFile, protocolFile, protocolWithIds.ignoredResults()));
    LOG.info("Ранг сохранён в файл: " + file.toAbsolutePath());
    return file;
  }

  private Path previousRatingFileOf(RatingCalculationParams params) {
    return params.previousRatingFile() == null
        ? null
        : resourcesDirectory.resolve(params.previousRatingFile());
  }

  private RatingSheets previousRatingOf(RatingCalculationParams params, Path previousRatingFile) {
    if (previousRatingFile == null) {
      LOG.info("Предыдущий ранг не указан: будет рассчитан первый ранг зачёта «" + params.series().russianName()
          + "»");
      return RatingSheets.of(params.series(), List.of());
    }
    LOG.info("Читаю предыдущий ранг «" + previousRatingFile.getFileName() + "»");
    RatingSheets previous = ratingParser.parse(previousRatingFile, params.series());
    LOG.info("В предыдущем ранге участников: " + previous.entries().size());
    return previous;
  }

  private static long participantsOf(CompetitionProtocol protocol) {
    return protocol.groupResults().stream()
        .mapToLong(group -> group.participants().size())
        .sum();
  }

  private static long finishersOf(CompetitionProtocol protocol) {
    return protocol.groupResults().stream()
        .flatMap(group -> group.participants().stream())
        .filter(ParticipantResult::hasResult)
        .count();
  }

  private static long newParticipantsIn(RatingSheets rating, RatingSheets previous) {
    Set<String> previousIds = previous.entries().stream()
        .map(RatingEntry::participantId)
        .collect(Collectors.toSet());
    return rating.entries().stream()
        .filter(entry -> !previousIds.contains(entry.participantId()))
        .count();
  }
}
