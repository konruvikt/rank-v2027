package ru.fsork.service;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;

/**
 * Формирует Excel-файл ранга (.xlsx) с листами «Мужчины», «Женщины» и «Метаданные».
 * Имя файла: {дата}_ранг.xlsx, где дата — префикс ГГГГММДД_ из имени папки соревнования.
 */
public class RatingExcelGeneratorService {

  private static final String METADATA_SHEET_NAME = "Метаданные";
  private static final List<String> HEADERS = List.of(
      "№", "ID участника", "Фамилия", "Имя", "Год рождения", "Команда", "Группа", "Ранг");
  private static final int RANK_COLUMN = HEADERS.size() - 1;
  private static final int RANK_SCALE = 2;
  private static final String RANK_FORMAT = "0.00";
  private static final Pattern EVENT_FOLDER_DATE = Pattern.compile("(\\d{8})_.+");
  private static final DateTimeFormatter EVENT_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
  private static final DateTimeFormatter DISPLAY_DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
  private static final DateTimeFormatter GENERATED_AT_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");
  private static final String NO_PREVIOUS_RATING = "отсутствует (первый ранг)";
  private static final Comparator<RatingEntry> BY_RANK_DESC = Comparator
      .comparing(RatingEntry::currentRank, Comparator.reverseOrder())
      .thenComparing(RatingEntry::lastName)
      .thenComparing(RatingEntry::firstName);

  private final Clock clock;

  public RatingExcelGeneratorService() {
    this(Clock.systemDefaultZone());
  }

  // Часы передаются извне, чтобы дата-время генерации в метаданных была предсказуемой в тестах.
  RatingExcelGeneratorService(Clock clock) {
    this.clock = Objects.requireNonNull(clock, "Часы генерации не указаны");
  }

  /**
   * Создаёт файл ранга в директории соревнования с листами мужчин и женщин.
   * Если участников какого-либо пола нет, соответствующий лист содержит только заголовок.
   *
   * @param ratingSheets        ранг зачёта с уже рассчитанными рангами
   * @param targetDirectory     существующая папка соревнования, имя которой начинается с ГГГГММДД_
   * @param previousRatingFile  файл предыдущего ранга, попадает в метаданные; {@code null}, если ранг первый
   * @param protocolFile        файл протокола, по которому обновлён ранг, попадает в метаданные
   * @throws IllegalArgumentException если ранг пуст, папка не существует, её имя не содержит дату
   *                                  или файл предыдущего ранга не найден
   * @return путь к записанному файлу ранга
   * @throws UncheckedIOException     если файл не удалось записать
   */
  public Path generateRatingFile(RatingSheets ratingSheets, Path targetDirectory, Path previousRatingFile,
      Path protocolFile) {
    Objects.requireNonNull(ratingSheets, "Ранг зачёта не указан");
    Objects.requireNonNull(targetDirectory, "Директория для файлов ранга не указана");
    Objects.requireNonNull(protocolFile, "Файл протокола не указан");
    if (ratingSheets.entries().isEmpty()) {
      throw new IllegalArgumentException("Лист ранга пуст: нечего записывать в Excel-файл");
    }
    if (!Files.isDirectory(targetDirectory)) {
      throw new IllegalArgumentException("Директория для файла ранга не существует: " + targetDirectory);
    }
    if (previousRatingFile != null && !Files.isRegularFile(previousRatingFile)) {
      throw new IllegalArgumentException("Файл предыдущего ранга не найден: " + previousRatingFile);
    }
    LocalDate eventDate = eventDateOf(targetDirectory);
    String generatedAt = LocalDateTime.now(clock).format(GENERATED_AT_FORMAT);
    List<MetadataItem> metadata = metadataOf(ratingSheets, targetDirectory, eventDate,
        previousRatingFile, protocolFile, generatedAt);
    Path file = targetDirectory.resolve(fileName(eventDate));
    writeWorkbook(file, ratingSheets, metadata);
    return file;
  }

  private static LocalDate eventDateOf(Path targetDirectory) {
    String folderName = folderNameOf(targetDirectory);
    Matcher matcher = EVENT_FOLDER_DATE.matcher(folderName);
    if (!matcher.matches()) {
      throw new IllegalArgumentException(
          "Имя папки соревнования должно начинаться с даты в формате ГГГГММДД_: " + targetDirectory);
    }
    try {
      return LocalDate.parse(matcher.group(1), EVENT_DATE_FORMAT);
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("В имени папки соревнования «" + folderName
          + "» некорректная дата «" + matcher.group(1) + "»", e);
    }
  }

  private static String folderNameOf(Path targetDirectory) {
    Path folder = targetDirectory.toAbsolutePath().getFileName();
    return folder == null ? "" : folder.toString();
  }

  private static String fileName(LocalDate eventDate) {
    return eventDate.format(EVENT_DATE_FORMAT) + "_ранг.xlsx";
  }

  private static String sheetName(Gender gender) {
    return switch (gender) {
      case MALE -> "Мужчины";
      case FEMALE -> "Женщины";
    };
  }

  private static List<RatingEntry> sortedEntriesOf(RatingSheet ratingSheet) {
    return ratingSheet.entries().stream()
        .sorted(BY_RANK_DESC)
        .toList();
  }

  private static List<MetadataItem> metadataOf(RatingSheets ratingSheets, Path targetDirectory, LocalDate eventDate,
      Path previousRatingFile, Path protocolFile, String generatedAt) {
    return List.of(
        new MetadataItem("Дата и время генерации", generatedAt),
        new MetadataItem("Соревнование", folderNameOf(targetDirectory)),
        new MetadataItem("Дата соревнования", eventDate.format(DISPLAY_DATE_FORMAT)),
        new MetadataItem("Зачёт", ratingSheets.series().name()),
        new MetadataItem("Файл протокола", protocolFile.getFileName().toString()),
        new MetadataItem("Файл предыдущего ранга",
            previousRatingFile == null ? NO_PREVIOUS_RATING : previousRatingFile.getFileName().toString()));
  }

  private static void writeWorkbook(Path file, RatingSheets ratingSheets, List<MetadataItem> metadata) {
    try (XSSFWorkbook workbook = new XSSFWorkbook();
         OutputStream out = Files.newOutputStream(file)) {
      CellStyle boldStyle = boldStyle(workbook);
      CellStyle rankStyle = rankStyle(workbook);
      for (Gender gender : Gender.values()) {
        Sheet sheet = workbook.createSheet(sheetName(gender));
        writeRatingSheet(sheet, sortedEntriesOf(ratingSheets.sheetOf(gender)), boldStyle, rankStyle);
      }
      writeMetadata(workbook.createSheet(METADATA_SHEET_NAME), metadata, boldStyle);
      workbook.write(out);
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось записать файл ранга " + file, e);
    }
  }

  private static void writeRatingSheet(Sheet sheet, List<RatingEntry> sortedEntries, CellStyle headerStyle,
      CellStyle rankStyle) {
    writeHeader(sheet, headerStyle);
    for (int index = 0; index < sortedEntries.size(); index++) {
      writeEntry(sheet.createRow(index + 1), index + 1, sortedEntries.get(index), rankStyle);
    }
    autoSizeColumns(sheet, HEADERS.size());
  }

  private static void writeHeader(Sheet sheet, CellStyle style) {
    Row header = sheet.createRow(0);
    for (int column = 0; column < HEADERS.size(); column++) {
      Cell cell = header.createCell(column);
      cell.setCellValue(HEADERS.get(column));
      cell.setCellStyle(style);
    }
  }

  private static void writeEntry(Row row, int place, RatingEntry entry, CellStyle rankStyle) {
    row.createCell(0).setCellValue(place);
    row.createCell(1).setCellValue(entry.participantId());
    row.createCell(2).setCellValue(entry.lastName());
    row.createCell(3).setCellValue(entry.firstName());
    if (entry.birthYear() != null) {
      row.createCell(4).setCellValue(entry.birthYear());
    }
    row.createCell(5).setCellValue(entry.team());
    row.createCell(6).setCellValue(entry.group().name());
    Cell rank = row.createCell(RANK_COLUMN);
    rank.setCellValue(entry.currentRank().setScale(RANK_SCALE, RoundingMode.HALF_UP).doubleValue());
    rank.setCellStyle(rankStyle);
  }

  private static void writeMetadata(Sheet sheet, List<MetadataItem> metadata, CellStyle labelStyle) {
    for (int index = 0; index < metadata.size(); index++) {
      MetadataItem item = metadata.get(index);
      Row row = sheet.createRow(index);
      Cell label = row.createCell(0);
      label.setCellValue(item.label());
      label.setCellStyle(labelStyle);
      row.createCell(1).setCellValue(item.value());
    }
    autoSizeColumns(sheet, 2);
  }

  private static CellStyle boldStyle(XSSFWorkbook workbook) {
    Font font = workbook.createFont();
    font.setBold(true);
    CellStyle style = workbook.createCellStyle();
    style.setFont(font);
    return style;
  }

  private static CellStyle rankStyle(XSSFWorkbook workbook) {
    CellStyle style = workbook.createCellStyle();
    style.setDataFormat(workbook.createDataFormat().getFormat(RANK_FORMAT));
    return style;
  }

  private static void autoSizeColumns(Sheet sheet, int columnCount) {
    for (int column = 0; column < columnCount; column++) {
      sheet.autoSizeColumn(column);
    }
  }

  private record MetadataItem(String label, String value) {
  }
}
