package ru.fsork.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import ru.fsork.dto.RatingCalculationParams;
import ru.fsork.dto.SeasonStart;
import ru.fsork.dto.StartSettings;
import ru.fsork.dto.YearSequenceParams;

/**
 * Последовательный расчёт всех стартов года одного зачёта. Папки стартов берутся из
 * {@code <каталог ресурсов>/<зачёт>/<год>}, старты считаются по порядку дат из имён папок. Ранг каждого старта
 * считается от ранга предыдущего старта этой же сессии.
 */
public class RatingSequenceService {

  private static final Logger LOG = Logger.getLogger(RatingSequenceService.class.getName());
  private static final Path DEFAULT_RESOURCES_DIRECTORY = Path.of("src", "main", "resources");
  // Имя папки старта начинается с даты ГГГГММДД_, поэтому сортировка по имени даёт хронологический порядок.
  private static final Pattern DATED_FOLDER = Pattern.compile("\\d{8}_.*");

  private final Path resourcesDirectory;
  private final RatingCalculationService calculation;

  public RatingSequenceService() {
    this(DEFAULT_RESOURCES_DIRECTORY, new RatingCalculationService());
  }

  RatingSequenceService(Path resourcesDirectory, RatingCalculationService calculation) {
    this.resourcesDirectory = Objects.requireNonNull(resourcesDirectory, "Каталог ресурсов не указан");
    this.calculation = Objects.requireNonNull(calculation, "Расчёт ранга не указан");
  }

  /**
   * Рассчитывает ранг по каждому старту года по порядку дат.
   *
   * @param params год, зачёт и предыдущий ранг для первого старта (или {@code null})
   * @param settingsOf запрашивает уровень и тип старта для очередного старта
   * @return пути к файлам рангов в порядке стартов
   */
  public List<Path> calculate(YearSequenceParams params, Function<SeasonStart, StartSettings> settingsOf) {
    Objects.requireNonNull(params, "Параметры расчёта не указаны");
    Objects.requireNonNull(settingsOf, "Запрос настроек старта не указан");
    List<SeasonStart> starts = startsOf(params);
    List<Path> files = new ArrayList<>();
    Path previousRatingFile = params.previousRatingFile();
    for (int index = 0; index < starts.size(); index++) {
      SeasonStart start = starts.get(index);
      LOG.info("Расчёт старта «" + start.folderName() + "» (" + (index + 1) + " из " + starts.size() + ")");
      StartSettings settings = settingsOf.apply(start);
      Path file = calculation.calculate(new RatingCalculationParams(settings.level(), params.series(),
          settings.startType(), start.protocolPath(), previousRatingFile));
      files.add(file);
      previousRatingFile = file.toAbsolutePath();
    }
    return files;
  }

  /**
   * Старты года в хронологическом порядке. Папки без даты в имени и папки без протокола пропускаются.
   */
  List<SeasonStart> startsOf(YearSequenceParams params) {
    Path yearFolder = resourcesDirectory.resolve(params.series().name()).resolve(String.valueOf(params.year()));
    if (!Files.isDirectory(yearFolder)) {
      throw new IllegalArgumentException(
          "Папка соревнований за " + params.year() + " год не найдена: " + yearFolder);
    }
    List<SeasonStart> starts = new ArrayList<>();
    for (Path folder : datedSubfolders(yearFolder)) {
      Optional<Path> protocol = protocolOf(folder);
      if (protocol.isEmpty()) {
        LOG.info("Папка «" + folder.getFileName() + "» пропущена: в ней нет PDF-протокола");
        continue;
      }
      starts.add(new SeasonStart(folder.getFileName().toString(),
          String.join("/", params.series().name(), String.valueOf(params.year()),
              folder.getFileName().toString(), protocol.get().getFileName().toString())));
    }
    if (starts.isEmpty()) {
      throw new IllegalStateException("В папке «" + yearFolder + "» не найдено ни одного протокола");
    }
    return starts;
  }

  private static List<Path> datedSubfolders(Path yearFolder) {
    try (Stream<Path> children = Files.list(yearFolder)) {
      return children
          .filter(Files::isDirectory)
          .filter(folder -> DATED_FOLDER.matcher(folder.getFileName().toString()).matches())
          .sorted()
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось прочитать папку соревнований «" + yearFolder + "»", e);
    }
  }

  private static Optional<Path> protocolOf(Path folder) {
    List<Path> protocols;
    try (Stream<Path> children = Files.list(folder)) {
      protocols = children
          .filter(file -> file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf"))
          .sorted()
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось прочитать папку старта «" + folder + "»", e);
    }
    if (protocols.isEmpty()) {
      return Optional.empty();
    }
    if (protocols.size() > 1) {
      throw new IllegalStateException("В папке старта «" + folder.getFileName() + "» должен быть один PDF-протокол, "
          + "найдено: " + protocols.size());
    }
    return Optional.of(protocols.get(0));
  }
}
