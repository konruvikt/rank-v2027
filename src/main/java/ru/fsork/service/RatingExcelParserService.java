package ru.fsork.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;

/**
 * Читает Excel-файл ранга, созданный {@link RatingExcelGeneratorService}: листы «Мужчины», «Женщины»
 * и «Метаданные». Файл должен относиться к тому зачёту, по которому выполняется расчёт.
 */
public class RatingExcelParserService {

  private static final String MALE_SHEET = "Мужчины";
  private static final String FEMALE_SHEET = "Женщины";
  private static final String METADATA_SHEET = "Метаданные";
  private static final String SERIES_LABEL = "Зачёт";
  private static final int ID_COLUMN = 1;
  private static final int LAST_NAME_COLUMN = 2;
  private static final int FIRST_NAME_COLUMN = 3;
  private static final int BIRTH_YEAR_COLUMN = 4;
  private static final int TEAM_COLUMN = 5;
  private static final int GROUP_COLUMN = 6;
  private static final int RANK_COLUMN = 7;
  private static final int RANK_SCALE = 2;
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
    List<RatingEntry> entries = new ArrayList<>();
    for (int rowIndex = FIRST_DATA_ROW; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
      Row row = sheet.getRow(rowIndex);
      if (row != null) {
        entries.add(readEntry(row, sheetName));
      }
    }
    return new RatingSheet(series, gender, entries);
  }

  private static Sheet sheetNamed(XSSFWorkbook workbook, String sheetName) {
    Sheet sheet = workbook.getSheet(sheetName);
    if (sheet == null) {
      throw new IllegalArgumentException("В файле ранга нет листа «" + sheetName + "»");
    }
    return sheet;
  }

  private static RatingEntry readEntry(Row row, String sheetName) {
    String location = "листе «" + sheetName + "», строка " + (row.getRowNum() + 1);
    return new RatingEntry(
        textOf(row.getCell(ID_COLUMN)),
        textOf(row.getCell(FIRST_NAME_COLUMN)),
        textOf(row.getCell(LAST_NAME_COLUMN)),
        birthYearOf(row.getCell(BIRTH_YEAR_COLUMN), location),
        textOf(row.getCell(TEAM_COLUMN)),
        ageGroupOf(textOf(row.getCell(GROUP_COLUMN)), location),
        rankOf(row.getCell(RANK_COLUMN), location));
  }

  private static AgeGroup ageGroupOf(String text, String location) {
    try {
      return AgeGroup.valueOf(text);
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
