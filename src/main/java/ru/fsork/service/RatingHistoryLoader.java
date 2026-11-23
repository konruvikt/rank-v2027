package ru.fsork.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import ru.fsork.config.RatingConfig;
import ru.fsork.dto.RatingHistory;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;

/**
 * Загрузка истории стартов для расчёта текущего старта. В окно попадают последние предыдущие старты: сначала из папки
 * года текущего старта, при нехватке — из папки прошлого года. Ранги читаются из кэша (файлов
 * {@code ГГГГММДД_ранг.xlsx}) без пересчёта.
 */
public class RatingHistoryLoader {

  private final int windowSize;
  private final RatingExcelParserService ratingParser = new RatingExcelParserService();

  public RatingHistoryLoader() {
    this(RatingConfig.windowSize());
  }

  RatingHistoryLoader(int windowSize) {
    if (windowSize < 1) {
      throw new IllegalArgumentException("Размер окна должен быть не меньше 1, а задан: " + windowSize);
    }
    this.windowSize = windowSize;
  }

  public RatingHistory load(Path eventFolder, RatingSeries series) {
    Objects.requireNonNull(eventFolder, "Папка соревнования не указана");
    Objects.requireNonNull(series, "Зачёт не указан");
    Path folder = eventFolder.toAbsolutePath().normalize();
    LocalDate eventDate = EventFolders.dateOf(folder).orElseThrow(() -> new IllegalArgumentException(
        "Имя папки соревнования «" + EventFolders.nameOf(folder) + "» должно начинаться с даты ГГГГММДД_"));
    List<StartRating> previousStarts = previousStartsOf(folder, folder.getParent(), eventDate, series);
    List<RatingSheets> starts = previousStarts.stream().map(StartRating::sheets).toList();
    List<String> startNames = previousStarts.stream().map(StartRating::name).toList();
    if (previousStarts.isEmpty()) {
      return new RatingHistory(starts, RatingSheets.of(series, List.of()), null, startNames);
    }
    StartRating latest = previousStarts.get(previousStarts.size() - 1);
    return new RatingHistory(starts, latest.sheets(), latest.file(), startNames);
  }

  /**
   * Предыдущие старты до даты текущего старта, которые попадают в окно, от старого к новому. Старт считается
   * предыдущим, если в его папке есть протокол или файл ранга. Для расчёта нужен ранг последнего из них,
   * поэтому берётся не меньше одного старта.
   */
  private List<StartRating> previousStartsOf(Path eventFolder, Path yearFolder, LocalDate eventDate, RatingSeries series) {
    if (yearFolder == null) {
      return List.of();
    }
    List<Path> folders = Stream.concat(previousYearStartFolders(yearFolder), EventFolders.datedSubfolders(yearFolder).stream())
        .filter(folder -> EventFolders.dateOf(folder).orElseThrow().isBefore(eventDate))
        .filter(folder -> EventFolders.protocolOf(folder).isPresent()
            || Files.isRegularFile(EventFolders.ratingFileOf(folder)))
        .toList();
    int limit = Math.max(windowSize - 1, 1);
    List<Path> window = folders.subList(Math.max(0, folders.size() - limit), folders.size());
    requireRatingFiles(eventFolder, window);
    return window.stream()
        .map(folder -> startRatingOf(folder, series))
        .toList();
  }

  private static void requireRatingFiles(Path eventFolder, List<Path> window) {
    List<String> withoutRating = window.stream()
        .filter(folder -> !Files.isRegularFile(EventFolders.ratingFileOf(folder)))
        .map(EventFolders::nameOf)
        .toList();
    if (!withoutRating.isEmpty()) {
      throw new IllegalStateException("Нельзя рассчитать ранг старта «" + EventFolders.nameOf(eventFolder) + "»: в окне есть старты без рассчитанного ранга: "
          + String.join(", ", withoutRating) + ". Сначала рассчитайте их по порядку дат.");
    }
  }


  private static Stream<Path> previousYearStartFolders(Path yearFolder) {
    return previousYearFolderOf(yearFolder)
        .map(EventFolders::datedSubfolders)
        .orElse(List.of())
        .stream();
  }

  private static Optional<Path> previousYearFolderOf(Path yearFolder) {
    String name = EventFolders.nameOf(yearFolder);
    if (yearFolder.getParent() == null || !name.matches("\\d{4}")) {
      return Optional.empty();
    }
    Path previous = yearFolder.getParent().resolve(String.valueOf(Integer.parseInt(name) - 1));
    return Files.isDirectory(previous) ? Optional.of(previous) : Optional.empty();
  }

  private StartRating startRatingOf(Path folder, RatingSeries series) {
    Path file = EventFolders.ratingFileOf(folder);
    if (!Files.isRegularFile(file)) {
      throw new IllegalStateException("Сначала рассчитайте ранг старта «" + EventFolders.nameOf(folder)
          + "»: нет файла «" + EventFolders.nameOf(file) + "»");
    }
    RatingSheets sheets = ratingParser.parse(file, series);
    if (sheets.entries().stream().anyMatch(entry -> entry.competitionRank() == null)) {
      throw new IllegalStateException("В файле ранга «" + EventFolders.nameOf(file)
          + "» нет значения «Ранг соревнования участника» у части участников: пересчитайте старт «"
          + EventFolders.nameOf(folder) + "»");
    }
    return new StartRating(EventFolders.nameOf(folder), sheets, file);
  }

  private record StartRating(String name, RatingSheets sheets, Path file) {
  }
}
