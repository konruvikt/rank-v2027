package ru.fsork.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * Последовательный расчёт всех стартов года одного зачёта. Старты берутся из папок года по дате в имени папки,
 * каждый старт считается от рангов предыдущих стартов (из кэша, см. {@link RatingHistoryLoader}).
 */
public class RatingSequenceService {

  private static final Logger LOG = Logger.getLogger(RatingSequenceService.class.getName());

  private final RatingCalculationService calculation;

  public RatingSequenceService() {
    this(new RatingCalculationService());
  }

  RatingSequenceService(RatingCalculationService calculation) {
    this.calculation = Objects.requireNonNull(calculation, "Расчёт ранга не указан");
  }

  /**
   * Рассчитывает ранг по каждому старту года по порядку дат.
   *
   * @param yearFolder папка года, например {@code FOREST\2026}
   * @return пути к файлам рангов в порядке стартов
   */
  public List<Path> calculate(Path yearFolder) {
    Objects.requireNonNull(yearFolder, "Папка года не указана");
    RecalculationGuard.requireLastYear(yearFolder.toAbsolutePath().normalize());
    List<Path> eventFolders = eventFoldersOf(yearFolder);
    List<Path> files = new ArrayList<>();
    for (int index = 0; index < eventFolders.size(); index++) {
      Path eventFolder = eventFolders.get(index);
      LOG.info("Расчёт старта «" + EventFolders.nameOf(eventFolder) + "» (" + (index + 1) + " из "
          + eventFolders.size() + ")");
      files.add(calculation.calculateStart(eventFolder));
    }
    return files;
  }

  /**
   * Папки стартов года с протоколом в хронологическом порядке. Папки без даты и без протокола пропускаются.
   */
  List<Path> eventFoldersOf(Path yearFolder) {
    if (!Files.isDirectory(yearFolder)) {
      throw new IllegalArgumentException("Папка года не найдена: " + yearFolder);
    }
    List<Path> folders = EventFolders.datedSubfolders(yearFolder).stream()
        .filter(folder -> EventFolders.protocolOf(folder).isPresent())
        .toList();
    if (folders.isEmpty()) {
      throw new IllegalStateException("В папке «" + yearFolder + "» не найдено ни одного протокола");
    }
    return folders;
  }
}
