package ru.fsork.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Проверки перед пересчётом: пересчитывать можно только последний старт года и только последний год. Иначе изменение
 * рангов повлияло бы на уже рассчитанные более поздние старты и годы.
 */
final class RecalculationGuard {

  private RecalculationGuard() {
  }

  static void requireLastYear(Path yearFolder) {
    if (yearFolder == null || yearFolder.getParent() == null || !EventFolders.nameOf(yearFolder).matches("\\d{4}")) {
      return;
    }
    int year = Integer.parseInt(EventFolders.nameOf(yearFolder));
    Optional<Integer> laterYear = yearFoldersOf(yearFolder.getParent()).stream()
        .filter(later -> later > year)
        .findFirst();
    if (laterYear.isPresent()) {
      throw new IllegalStateException("Нельзя пересчитать год " + year + ": существует более поздний год "
          + laterYear.get() + ". Пересчитывать можно только последний год.");
    }
  }

  static void requireLastStart(Path eventFolder) {
    Path yearFolder = eventFolder.getParent();
    if (yearFolder == null) {
      return;
    }
    LocalDate eventDate = EventFolders.dateOf(eventFolder).orElseThrow(() -> new IllegalArgumentException(
        "Имя папки соревнования «" + EventFolders.nameOf(eventFolder) + "» должно начинаться с даты ГГГГММДД_"));
    Optional<Path> laterStart = EventFolders.datedSubfolders(yearFolder).stream()
        .filter(folder -> EventFolders.dateOf(folder).orElseThrow().isAfter(eventDate))
        .filter(folder -> EventFolders.protocolOf(folder).isPresent() || Files.isRegularFile(EventFolders.ratingFileOf(folder)))
        .findFirst();
    if (laterStart.isPresent()) {
      throw new IllegalStateException("Нельзя пересчитать старт «" + EventFolders.nameOf(eventFolder)
          + "»: позже в этом году есть старт «" + EventFolders.nameOf(laterStart.get())
          + "». Пересчитывать можно только последний старт года.");
    }
  }

  private static List<Integer> yearFoldersOf(Path forest) {
    if (!Files.isDirectory(forest)) {
      return List.of();
    }
    try (Stream<Path> children = Files.list(forest)) {
      return children
          .filter(Files::isDirectory)
          .map(EventFolders::nameOf)
          .filter(name -> name.matches("\\d{4}"))
          .map(Integer::parseInt)
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось прочитать папку «" + forest + "»", e);
    }
  }
}
