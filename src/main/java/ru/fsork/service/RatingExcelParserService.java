package ru.fsork.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.SportRank;

/**
 * Читает Excel-файл ранга, созданный {@link RatingExcelGeneratorService}: листы «Мужчины», «Женщины»
 * и «Метаданные». Файл должен относиться к тому зачёту, по которому выполняется расчёт.
 */
public class RatingExcelParserService {

  private static final String MALE_SHEET = "Мужчины";
  private static final String FEMALE_SHEET = "Женщины";
  private static final String METADATA_SHEET = "Метаданные";
  private static final String SERIES_LABEL = "Зачёт";
  private static final List<RatingColumn> REQUIRED_COLUMNS = List.of(RatingColumn.PARTICIPANT_ID,
      RatingColumn.LAST_NAME, RatingColumn.FIRST_NAME, RatingColumn.BIRTH_YEAR, RatingColumn.TEAM,
      RatingColumn.GROUP, RatingColumn.RANK);
  private static final List<RatingColumn> OPTIONAL_COLUMNS = List.of(RatingColumn.COMPETITION_RANK,
      RatingColumn.SPORT_RANK, RatingColumn.RAW_RANK);
  // Заголовок Ri до переименования: файлы, созданные раньше, читаются через него.
  private static final String LEGACY_COMPETITION_RANK_TITLE = "Ранг соревнования участника";
  private static final int RANK_SCALE = 2;
  private static final int HEADER_ROW = 0;
  private static final int FIRST_DATA_ROW = 1;
  private static final DataFormatter FORMATTER = new DataFormatter();

  /**
   * Читает ранг зачёта из файла.
   *
   * @param ratingFile существующий xlsx-файл ранга
   * @param series     зачёт, для которого выполняется расчёт; должен совпадать с зачётом в метаданных файла
   * @throws IllegalArgumentException если файл не найден, зачёт не совпадает или строка ранга некорректна
   * @throws UncheckedIOException     если файл не удалось прочитать
   */
  public RatingSheets parse(Path ratingFile, RatingSeries series) {
    Objects.requireNonNull(ratingFile, "Файл ранга не указан");
    Objects.requireNonNull(series, "Зачёт не указан");
    if (!Files.isRegularFile(ratingFile)) {
      throw new IllegalArgumentException("Файл ранга не найден: " + ratingFile);
    }
    try (InputStream in = Files.newInputStream(ratingFile); XSSFWorkbook workbook = new XSSFWorkbook(in)) {
      checkSeries(workbook, ratingFile, series);
      RatingSheet male = readSheet(workbook, MALE_SHEET, series, Gender.MALE);
      RatingSheet female = readSheet(workbook, FEMALE_SHEET, series, Gender.FEMALE);
      return new RatingSheets(male, female);
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось прочитать файл ранга " + ratingFile, e);
    }
  }

  /**
   * Проверяет, есть ли в файле ранга столбец «Ранг этого соревнования участника» (в том числе под прежним заголовком).
   * Файлы, созданные до появления этого столбца, не содержат Ri и не годятся для кэша.
   */
  public boolean hasCompetitionRankColumn(Path ratingFile) {
    Objects.requireNonNull(ratingFile, "Файл ранга не указан");
    if (!Files.isRegularFile(ratingFile)) {
      throw new IllegalArgumentException("Файл ранга не найден: " + ratingFile);
    }
    try (InputStream in = Files.newInputStream(ratingFile); XSSFWorkbook workbook = new XSSFWorkbook(in)) {
      return columnsOf(sheetNamed(workbook, MALE_SHEET), MALE_SHEET).containsKey(RatingColumn.COMPETITION_RANK);
    } catch (IOException e) {
      throw new UncheckedIOException("Не удалось прочитать файл ранга " + ratingFile, e);
    }
  }

  private static void checkSeries(XSSFWorkbook workbook, Path ratingFile, RatingSeries series) {
    String fileSeries = seriesOf(workbook);
    if (fileSeries == null) {
      throw new IllegalArgumentException("В файле ранга «" + ratingFile.getFileName()
          + "» не указан зачёт на листе «" + METADATA_SHEET + "»");
    }
    if (!series.name().equals(fileSeries)) {
      throw new IllegalArgumentException("Ранг в файле «" + ratingFile.getFileName() + "» относится к зачёту "
          + fileSeries + ", а расчёт выполняется для зачёта " + series.name());
    }
  }

  private static String seriesOf(XSSFWorkbook workbook) {
    Sheet metadata = sheetNamed(workbook, METADATA_SHEET);
    for (Row row : metadata) {
      if (SERIES_LABEL.equals(textOf(row.getCell(0)))) {
        return textOf(row.getCell(1));
      }
    }
    return null;
  }

  private static RatingSheet readSheet(XSSFWorkbook workbook, String sheetName, RatingSeries series, Gender gender) {
    Sheet sheet = sheetNamed(workbook, sheetName);
    Map<RatingColumn, Integer> columns = columnsOf(sheet, sheetName);
    List<RatingEntry> entries = new ArrayList<>();
    for (int rowIndex = FIRST_DATA_ROW; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
      Row row = sheet.getRow(rowIndex);
      if (row != null && !isBlank(row)) {
        entries.add(readEntry(row, sheetName, columns));
      }
    }
    return new RatingSheet(series, gender, entries);
  }

  // Строка без непустых ячеек — пустая строка листа (например, оставшаяся после удаления участника), а не участник.
  private static boolean isBlank(Row row) {
    for (Cell cell : row) {
      if (!textOf(cell).isEmpty()) {
        return false;
      }
    }
    return true;
  }

  private static Map<RatingColumn, Integer> columnsOf(Sheet sheet, String sheetName) {
    Map<String, Integer> indexByTitle = new HashMap<>();
    Row header = sheet.getRow(HEADER_ROW);
    if (header != null) {
      for (Cell cell : header) {
        indexByTitle.put(textOf(cell), cell.getColumnIndex());
      }
    }
    Map<RatingColumn, Integer> columns = new EnumMap<>(RatingColumn.class);
    for (RatingColumn column : REQUIRED_COLUMNS) {
      Integer index = indexByTitle.get(column.title());
      if (index == null) {
        throw new IllegalArgumentException("В листе «" + sheetName + "» файла ранга нет столбца «"
            + column.title() + "»");
      }
      columns.put(column, index);
    }
    for (RatingColumn column : OPTIONAL_COLUMNS) {
      Integer index = indexByTitle.get(column.title());
      if (index == null && column == RatingColumn.COMPETITION_RANK) {
        index = indexByTitle.get(LEGACY_COMPETITION_RANK_TITLE);
      }
      if (index != null) {
        columns.put(column, index);
      }
    }
    return columns;
  }

  private static Sheet sheetNamed(XSSFWorkbook workbook, String sheetName) {
    Sheet sheet = workbook.getSheet(sheetName);
    if (sheet == null) {
      throw new IllegalArgumentException("В файле ранга нет листа «" + sheetName + "»");
    }
    return sheet;
  }

  private static RatingEntry readEntry(Row row, String sheetName, Map<RatingColumn, Integer> columns) {
    String location = "листе «" + sheetName + "», строка " + (row.getRowNum() + 1);
    return new RatingEntry(
        textOf(cellOf(row, columns, RatingColumn.PARTICIPANT_ID)),
        textOf(cellOf(row, columns, RatingColumn.FIRST_NAME)),
        textOf(cellOf(row, columns, RatingColumn.LAST_NAME)),
        birthYearOf(cellOf(row, columns, RatingColumn.BIRTH_YEAR), location),
        textOf(cellOf(row, columns, RatingColumn.TEAM)),
        sportRankOf(row, columns, location),
        ageGroupOf(textOf(cellOf(row, columns, RatingColumn.GROUP)), location),
        rankOf(cellOf(row, columns, RatingColumn.RANK), location),
        competitionRankOf(row, columns, location),
        List.of(),
        optionalRankOf(row, columns, RatingColumn.RAW_RANK, location),
        null);
  }

  private static Cell cellOf(Row row, Map<RatingColumn, Integer> columns, RatingColumn column) {
    return row.getCell(columns.get(column));
  }

  private static SportRank sportRankOf(Row row, Map<RatingColumn, Integer> columns, String location) {
    if (!columns.containsKey(RatingColumn.SPORT_RANK)) {
      return null;
    }
    String text = textOf(cellOf(row, columns, RatingColumn.SPORT_RANK));
    if (text.isEmpty()) {
      return null;
    }
    try {
      return SportRank.ofLabel(text);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("Неизвестный разряд «" + text + "» в " + location, e);
    }
  }

  private static BigDecimal competitionRankOf(Row row, Map<RatingColumn, Integer> columns, String location) {
    return optionalRankOf(row, columns, RatingColumn.COMPETITION_RANK, location);
  }

  private static BigDecimal optionalRankOf(Row row, Map<RatingColumn, Integer> columns, RatingColumn column,
      String location) {
    if (!columns.containsKey(column)) {
      return null;
    }
    Cell cell = cellOf(row, columns, column);
    if (textOf(cell).isEmpty()) {
      return null;
    }
    return rankOf(cell, location);
  }

  private static AgeGenderGroup ageGroupOf(String text, String location) {
    try {
      return AgeGenderGroup.ofLabel(text);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("Неизвестная возрастная группа «" + text + "» в " + location, e);
    }
  }

  private static Integer birthYearOf(Cell cell, String location) {
    String text = textOf(cell);
    if (text.isEmpty()) {
      return null;
    }
    try {
      return Integer.valueOf(text);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Некорректный год рождения «" + text + "» в " + location, e);
    }
  }

  private static BigDecimal rankOf(Cell cell, String location) {
    if (cell == null || cell.getCellType() != CellType.NUMERIC) {
      throw new IllegalArgumentException("Ранг в " + location + " должен быть числом");
    }
    return BigDecimal.valueOf(cell.getNumericCellValue()).setScale(RANK_SCALE, RoundingMode.HALF_UP);
  }

  private static String textOf(Cell cell) {
    return cell == null ? "" : FORMATTER.formatCellValue(cell).trim();
  }
}
