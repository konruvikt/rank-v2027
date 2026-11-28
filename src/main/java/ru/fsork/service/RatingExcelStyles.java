package ru.fsork.service;

import java.awt.Color;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import ru.fsork.dto.RatingSeries;

/**
 * Стили ячеек листа ранга. Стили создаются один раз на книгу и переиспользуются: POI ограничивает число стилей.
 */
final class RatingExcelStyles {

  private static final String RANK_FORMAT = "0.00";
  private static final String RANK_CHANGE_FORMAT = "+0.00;-0.00;0.00";
  private static final String PLACE_CHANGE_FORMAT = "+0;-0;\"-\"";
  private static final Color GREEN = new Color(0x00, 0x80, 0x00);
  private static final Color RED = new Color(0xFF, 0x00, 0x00);
  private static final Color GREY = new Color(0x80, 0x80, 0x80);

  private final XSSFWorkbook workbook;
  private final Map<String, CellStyle> cache = new HashMap<>();

  RatingExcelStyles(XSSFWorkbook workbook) {
    this.workbook = workbook;
  }

  CellStyle header() {
    return cached("header", () -> {
      XSSFFont font = workbook.createFont();
      font.setBold(true);
      CellStyle style = workbook.createCellStyle();
      style.setFont(font);
      return style;
    });
  }

  CellStyle rank(RatingSeries series, double position) {
    int[] rgb = RankGradient.backgroundRgb(series, position);
    boolean whiteText = RankGradient.hasWhiteText(position);
    return cached("rank" + Arrays.toString(rgb) + whiteText, () -> filled(
        new Color(rgb[0], rgb[1], rgb[2]), whiteText ? Color.WHITE : Color.BLACK, RANK_FORMAT));
  }

  CellStyle previousRank() {
    return cached("previousRank", () -> numberFormat(RANK_FORMAT));
  }

  CellStyle previousPlace() {
    return cached("previousPlace", () -> numberFormat("0"));
  }

  CellStyle rankChange(int sign) {
    return cached("rankChange" + sign, () -> numberFormat(RANK_CHANGE_FORMAT, colorOf(sign)));
  }

  CellStyle placeChange(int sign) {
    return cached("placeChange" + sign, () -> numberFormat(PLACE_CHANGE_FORMAT, colorOf(sign)));
  }

  /**
   * Копия стиля ячейки с толстой верхней границей: разделитель между рангами выше и ниже 50.0.
   */
  CellStyle withThickTopBorder(CellStyle base) {
    return cached("thickTop" + base.getIndex(), () -> {
      CellStyle style = workbook.createCellStyle();
      style.cloneStyleFrom(base);
      style.setBorderTop(BorderStyle.THICK);
      return style;
    });
  }

  private static Color colorOf(int sign) {
    if (sign > 0) {
      return GREEN;
    }
    return sign < 0 ? RED : GREY;
  }

  private CellStyle cached(String key, Supplier<CellStyle> factory) {
    return cache.computeIfAbsent(key, ignored -> factory.get());
  }

  private CellStyle filled(Color background, Color text, String format) {
    CellStyle style = numberFormat(format);
    XSSFColor fill = new XSSFColor(background, null);
    ((XSSFCellStyle) style).setFillForegroundColor(fill);
    style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
    style.setFont(fontWith(text));
    return style;
  }

  private CellStyle numberFormat(String format) {
    CellStyle style = workbook.createCellStyle();
    style.setDataFormat(workbook.createDataFormat().getFormat(format));
    return style;
  }

  private CellStyle numberFormat(String format, Color fontColor) {
    CellStyle style = numberFormat(format);
    style.setFont(fontWith(fontColor));
    return style;
  }

  private XSSFFont fontWith(Color color) {
    XSSFFont font = workbook.createFont();
    font.setColor(new XSSFColor(color, null));
    return font;
  }
}
