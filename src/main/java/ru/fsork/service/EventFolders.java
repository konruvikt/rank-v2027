package ru.fsork.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Папки соревнований: дата из имени папки, папки стартов внутри папки года и PDF-протокол внутри папки старта.
 * Имя папки старта начинается с даты ГГГГММДД_, например «20260502_Онежская_весна_классика».
 */
final class EventFolders {

  static final String RATING_FILE_SUFFIX = "_ранг.xlsx";
  private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
  private static final Pattern DATED_FOLDER = Pattern.compile("(\\d{8})(_.*)?");
  private static final Pattern RATING_FILE = Pattern.compile("\\d{8}" + Pattern.quote(RATING_FILE_SUFFIX));

  private EventFolders() {
  }

  static String nameOf(Path path) {
    return path.getFileName().toString();
  }

  static Optional<LocalDate> dateOf(Path folder) {
    Matcher matcher = DATED_FOLDER.matcher(nameOf(folder));
    if (!matcher.matches()) {
      return Optional.empty();
    }
    try {
      return Optional.of(LocalDate.parse(matcher.group(1), DATE_FORMAT));
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException(
          "В имени папки «" + nameOf(folder) + "» некорректная дата: ожидается ГГГГММДД_", e);
    }
  }

  /**
   * Папки с датой в имени, отсортированные по дате. Папки без даты пропускаются.
   */
  static List<Path> datedSubfolders(Path folder) {
    if (!Files.isDirectory(folder)) {
      return List.of();
    }
    try (Stream<Path> children = Files.list(folder)) {
      return children
          .filter(Files::isDirectory)
          .filter(child -> dateOf(child).isPresent())
          .sorted(Comparator.comparing((Path child) -> dateOf(child).orElseThrow()).thenComparing(EventFolders::nameOf))
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось прочитать папку «" + folder + "»", e);
    }
  }

  /**
   * PDF-протокол папки старта. Протокола может не быть; если их несколько, непонятно, какой читать, и это ошибка.
   */
  static Optional<Path> protocolOf(Path eventFolder) {
    List<Path> protocols = filesIn(eventFolder, name -> name.toLowerCase(Locale.ROOT).endsWith(".pdf"));
    if (protocols.size() > 1) {
      throw new IllegalStateException("В папке «" + nameOf(eventFolder) + "» должен быть один PDF-протокол, найдено: "
          + protocols.size());
    }
    return protocols.stream().findFirst();
  }

  static Path requiredProtocolOf(Path eventFolder) {
    return protocolOf(eventFolder).orElseThrow(() -> new IllegalArgumentException(
        "В папке соревнования «" + nameOf(eventFolder) + "» нет PDF-протокола"));
  }

  /**
   * Файл ранга старта: {@code ГГГГММДД_ранг.xlsx} в папке старта, дата берётся из имени папки.
   */
  static Path ratingFileOf(Path eventFolder) {
    LocalDate date = dateOf(eventFolder).orElseThrow(() -> new IllegalArgumentException(
        "Имя папки «" + nameOf(eventFolder) + "» должно начинаться с даты ГГГГММДД_"));
    return eventFolder.resolve(DATE_FORMAT.format(date) + RATING_FILE_SUFFIX);
  }

  /**
   * Файлы рангов, лежащие прямо в папке: {@code ГГГГММДД_ранг.xlsx}.
   */
  static List<Path> ratingFilesIn(Path folder) {
    return filesIn(folder, name -> RATING_FILE.matcher(name).matches());
  }

  private static List<Path> filesIn(Path folder, Predicate<String> nameFilter) {
    if (!Files.isDirectory(folder)) {
      return List.of();
    }
    try (Stream<Path> children = Files.list(folder)) {
      return children
          .filter(Files::isRegularFile)
          .filter(file -> nameFilter.test(nameOf(file)))
          .sorted()
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось прочитать папку «" + folder + "»", e);
    }
  }
}
