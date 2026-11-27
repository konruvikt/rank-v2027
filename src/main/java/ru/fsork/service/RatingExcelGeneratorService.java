package ru.fsork.service;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingFileRequest;
import ru.fsork.dto.RatingParameter;
import ru.fsork.dto.RankCalculationDetails;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.WindowRank;
import ru.fsork.dto.WindowStart;

/**
 * Формирует Excel-файл ранга (.xlsx) с листами «Мужчины», «Женщины» и «Метаданные».
 * Имя файла: {дата}_ранг.xlsx, где дата — префикс ГГГГММДД_ из имени папки соревнования.
 * На листах участников: первая строка и первые три столбца закреплены, включён фильтр, id участника — последний столбец.
 */
public class RatingExcelGeneratorService {

  private static final String METADATA_SHEET_NAME = "Метаданные";
  private static final String IGNORED_RESULT_LABEL = "Проигнорированный результат";
  private static final Pattern EVENT_FOLDER_DATE = Pattern.compile("(\\d{8})(_.*)?");
  private static final DateTimeFormatter EVENT_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
  private static final DateTimeFormatter DISPLAY_DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
  private static final DateTimeFormatter GENERATED_AT_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");
  private static final String NO_PREVIOUS_RATING = "отсутствует (первый ранг)";
  private static final int RANK_SCALE = 2;
  private static final int MULTIPLIER_SCALE = 4;
  private static final String WINDOW_RANK_SEPARATOR = "х";
  private static final int FROZEN_COLUMNS = 3;
  private static final int FROZEN_ROWS = 1;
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
   * Создаёт файл ранга в папке соревнования с листами мужчин и женщин.
   * Если участников какого-либо пола нет, соответствующий лист содержит только заголовок.
   *
   * @param request текущий и предыдущий ранг зачёта, папка соревнования, файлы предыдущего ранга и протокола
   * @return путь к записанному файлу ранга
   * @throws IllegalArgumentException если ранг пуст, зачёты рангов не совпадают, папка не существует,
   *                                  её имя не содержит дату или файл предыдущего ранга не найден
   * @throws UncheckedIOException     если файл не удалось записать
   */
  public Path generateRatingFile(RatingFileRequest request) {
    RatingSheets ratingSheets = request.ratingSheets();
    RatingSheets previousSheets = request.previousRatingSheets();
    Path targetDirectory = request.targetDirectory();
    Path previousRatingFile = request.previousRatingFile();
    if (ratingSheets.entries().isEmpty()) {
      throw new IllegalArgumentException("Лист ранга пуст: нечего записывать в Excel-файл");
    }
    if (previousSheets.series() != ratingSheets.series()) {
      throw new IllegalArgumentException("Предыдущий ранг относится к зачёту " + previousSheets.series().name()
          + ", а записывается ранг зачёта " + ratingSheets.series().name());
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
        previousRatingFile, request.protocolFile(), generatedAt, request.ignoredResults(),
        request.parameters());
    Path file = targetDirectory.resolve(fileName(eventDate));
    writeWorkbook(file, ratingSheets, previousSheets, metadata, request.groupAverageSportRanks());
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
      Path previousRatingFile, Path protocolFile, String generatedAt, List<String> ignoredResults,
      List<RatingParameter> parameters) {
    return Stream.concat(
            Stream.concat(
                Stream.of(
                    new MetadataItem("Дата и время генерации", generatedAt),
                    new MetadataItem("Соревнование", folderNameOf(targetDirectory)),
                    new MetadataItem("Дата соревнования", eventDate.format(DISPLAY_DATE_FORMAT)),
                    new MetadataItem("Зачёт", ratingSheets.series().name()),
                    new MetadataItem("Файл протокола", protocolFile.getFileName().toString()),
                    new MetadataItem("Файл предыдущего ранга",
                        previousRatingFile == null ? NO_PREVIOUS_RATING : previousRatingFile.getFileName().toString())),
                parameters.stream().map(parameter -> new MetadataItem(parameter.label(), parameter.value()))),
            ignoredResults.stream().map(message -> new MetadataItem(IGNORED_RESULT_LABEL, message)))
        .toList();
  }

  private static void writeWorkbook(Path file, RatingSheets ratingSheets, RatingSheets previousSheets,
      List<MetadataItem> metadata, Map<AgeGenderGroup, BigDecimal> groupAverageSportRanks) {
    try (XSSFWorkbook workbook = new XSSFWorkbook();
         OutputStream out = Files.newOutputStream(file)) {
      RatingExcelStyles styles = new RatingExcelStyles(workbook);
      for (Gender gender : Gender.values()) {
        Sheet sheet = workbook.createSheet(sheetName(gender));
        writeRatingSheet(sheet, ratingSheets.sheetOf(gender), previousSheets.sheetOf(gender),
            ratingSheets.series(), styles, groupAverageSportRanks);
      }
      writeMetadata(workbook.createSheet(METADATA_SHEET_NAME), metadata, styles.header());
      workbook.write(out);
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось записать файл ранга " + file, e);
    }
  }

  private static void writeRatingSheet(Sheet sheet, RatingSheet ratingSheet, RatingSheet previousSheet,
      RatingSeries series, RatingExcelStyles styles, Map<AgeGenderGroup, BigDecimal> groupAverageSportRanks) {
    List<RatingEntry> sortedEntries = sortedEntriesOf(ratingSheet);
    Map<String, PreviousStanding> previousById = previousStandingsOf(previousSheet);
    writeHeader(sheet, styles.header());
    for (int index = 0; index < sortedEntries.size(); index++) {
      int place = index + 1;
      writeEntry(sheet.createRow(place), place, sortedEntries.get(index), previousById,
          sortedEntries.size(), series, styles, groupAverageSportRanks);
    }
    sheet.createFreezePane(FROZEN_COLUMNS, FROZEN_ROWS);
    sheet.setAutoFilter(new CellRangeAddress(0, sortedEntries.size(), 0, RatingColumn.values().length - 1));
    autoSizeColumns(sheet, RatingColumn.values().length);
  }

  private static Map<String, PreviousStanding> previousStandingsOf(RatingSheet previousSheet) {
    Map<String, PreviousStanding> standings = new HashMap<>();
    List<RatingEntry> previousEntries = sortedEntriesOf(previousSheet);
    for (int index = 0; index < previousEntries.size(); index++) {
      RatingEntry entry = previousEntries.get(index);
      standings.put(entry.participantId(), new PreviousStanding(entry.currentRank(), index + 1));
    }
    return standings;
  }

  // Имя и фамилия пишутся в одном регистре: первая буква заглавная, остальные строчные.
  private static String capitalized(String name) {
    String lower = name.toLowerCase(Locale.ROOT);
    return lower.isEmpty() ? lower : lower.substring(0, 1).toUpperCase(Locale.ROOT) + lower.substring(1);
  }

  private static void writeHeader(Sheet sheet, CellStyle style) {
    Row header = sheet.createRow(0);
    for (RatingColumn column : RatingColumn.values()) {
      Cell cell = header.createCell(column.ordinal());
      cell.setCellValue(column.title());
      cell.setCellStyle(style);
    }
  }

  private static void writeEntry(Row row, int place, RatingEntry entry, Map<String, PreviousStanding> previousById,
      int participants, RatingSeries series, RatingExcelStyles styles,
      Map<AgeGenderGroup, BigDecimal> groupAverageSportRanks) {
    setNumber(row, RatingColumn.PLACE, place);
    setText(row, RatingColumn.LAST_NAME, capitalized(entry.lastName()));
    setText(row, RatingColumn.FIRST_NAME, capitalized(entry.firstName()));
    if (entry.sportRank() != null) {
      setText(row, RatingColumn.SPORT_RANK, entry.sportRank().label());
    }
    if (entry.birthYear() != null) {
      setNumber(row, RatingColumn.BIRTH_YEAR, entry.birthYear());
    }
    setText(row, RatingColumn.TEAM, entry.team());
    setText(row, RatingColumn.GROUP, entry.group().name());
    BigDecimal rank = entry.currentRank().setScale(RANK_SCALE, RoundingMode.HALF_UP);
    Cell rankCell = setNumber(row, RatingColumn.RANK, rank.doubleValue());
    rankCell.setCellStyle(styles.rank(series, RankGradient.positionOf(place, participants)));
    PreviousStanding previous = previousById.get(entry.participantId());
    if (previous != null) {
      writeChanges(row, place, rank, previous, styles);
    }
    Cell competitionRankCell = row.createCell(RatingColumn.COMPETITION_RANK.ordinal());
    if (entry.competitionRank() != null) {
      BigDecimal competitionRank = entry.competitionRank().setScale(RANK_SCALE, RoundingMode.HALF_UP);
      competitionRankCell.setCellValue(competitionRank.doubleValue());
    }
    BigDecimal groupAverageSportRank = groupAverageSportRanks.get(entry.group());
    if (groupAverageSportRank != null) {
      setNumber(row, RatingColumn.GROUP_AVERAGE_SPORT_RANK, groupAverageSportRank.doubleValue());
    }
    setText(row, RatingColumn.PARTICIPANT_ID, entry.participantId());
    if (!entry.previousWindowRanks().isEmpty()) {
      setText(row, RatingColumn.WINDOW_WEIGHTED_RANKS, entry.previousWindowRanks().stream()
          .map(RatingExcelGeneratorService::formatWindowRank)
          .collect(Collectors.joining("; ")));
    }
    if (entry.rawCurrentRank() != null) {
      BigDecimal rawRank = entry.rawCurrentRank().setScale(RANK_SCALE, RoundingMode.HALF_UP);
      setNumber(row, RatingColumn.RAW_RANK, rawRank.doubleValue());
    }
    if (entry.calculationDetails() != null) {
      writeCalculationDetails(row, entry.calculationDetails());
    }
  }

  /**
   * Промежуточные значения расчёта Ri для проверки: множитель выводится с большей точностью, чем ранги.
   */
  private static void writeCalculationDetails(Row row, RankCalculationDetails details) {
    setNumber(row, RatingColumn.TIME_RATIO, scaled(details.timeRatio(), MULTIPLIER_SCALE));
    setNumber(row, RatingColumn.COMPARATIVE_RANK, scaled(details.comparativeRank(), RANK_SCALE));
    setNumber(row, RatingColumn.PLACE_MULTIPLIER, scaled(details.placeMultiplier(), MULTIPLIER_SCALE));
  }

  private static double scaled(BigDecimal value, int scale) {
    return value.setScale(scale, RoundingMode.HALF_UP).doubleValue();
  }

  /**
   * Ri и коэффициент старта в виде «Ri х k», например «99.46х0.99».
   */
  private static String formatWindowRank(WindowRank windowRank) {
    return windowRank.competitionRank().setScale(RANK_SCALE, RoundingMode.HALF_UP).toPlainString()
        + WINDOW_RANK_SEPARATOR
        + windowRank.coefficient().setScale(RANK_SCALE, RoundingMode.HALF_UP).toPlainString();
  }

  private static void writeChanges(Row row, int place, BigDecimal rank, PreviousStanding previous,
      RatingExcelStyles styles) {
    BigDecimal previousRank = previous.rank().setScale(RANK_SCALE, RoundingMode.HALF_UP);
    BigDecimal rankChange = rank.subtract(previousRank);
    int placeChange = previous.place() - place;
    setNumber(row, RatingColumn.PREVIOUS_RANK, previousRank.doubleValue())
        .setCellStyle(styles.previousRank());
    setNumber(row, RatingColumn.RANK_CHANGE, rankChange.doubleValue())
        .setCellStyle(styles.rankChange(rankChange.signum()));
    setNumber(row, RatingColumn.PREVIOUS_PLACE, previous.place())
        .setCellStyle(styles.previousPlace());
    setNumber(row, RatingColumn.PLACE_CHANGE, placeChange)
        .setCellStyle(styles.placeChange(Integer.signum(placeChange)));
  }

  private static Cell setNumber(Row row, RatingColumn column, double value) {
    Cell cell = row.createCell(column.ordinal());
    cell.setCellValue(value);
    return cell;
  }

  private static void setText(Row row, RatingColumn column, String value) {
    row.createCell(column.ordinal()).setCellValue(value);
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

  private static void autoSizeColumns(Sheet sheet, int columnCount) {
    for (int column = 0; column < columnCount; column++) {
      sheet.autoSizeColumn(column);
    }
  }

  private record PreviousStanding(BigDecimal rank, int place) {
  }

  private record MetadataItem(String label, String value) {
  }
}
