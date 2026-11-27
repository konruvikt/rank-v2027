package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.RankCalculationDetails;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingFileRequest;
import ru.fsork.dto.RatingParameter;
import ru.fsork.dto.WindowStart;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.SportRank;
import ru.fsork.dto.WindowRank;

class RatingExcelGeneratorServiceTest {

  private static final List<String> HEADERS = List.of(
      "№", "Фамилия", "Имя", "Разряд", "Год рождения", "Команда", "Группа", "Текущий ранг", "Пред. ранг", "Изм. ранга",
      "Пред. место", "Изм. места", "Ранг предыдущих стартов", "Ранг соревнования участника",
      "Текущий ранг без приведения к 100", "Первый множитель: t_сравнит / t_участника", "Rсор",
      "Средний разряд группы", "Третий множитель: 1 − k × ((S − 1) / (N − 1))", "ID участника");
  private static final int PLACE = 0;
  private static final int LAST_NAME = 1;
  private static final int FIRST_NAME = 2;
  private static final int SPORT_RANK = 3;
  private static final int BIRTH_YEAR = 4;
  private static final int RANK = 7;
  private static final int PREVIOUS_RANK = 8;
  private static final int RANK_CHANGE = 9;
  private static final int PREVIOUS_PLACE = 10;
  private static final int PLACE_CHANGE = 11;
  private static final int WINDOW_RANKS = 12;
  private static final int COMPETITION_RANK = 13;
  private static final int RAW_RANK = 14;
  private static final int TIME_RATIO = 15;
  private static final int COMPARATIVE_RANK = 16;
  private static final int GROUP_AVERAGE_SPORT_RANK = 17;
  private static final int PLACE_MULTIPLIER = 18;
  private static final int ID = 19;

  private static final String RANK_CHANGE_FORMAT = "+0.00;-0.00;0.00";
  private static final String PLACE_CHANGE_FORMAT = "+0;-0;\"-\"";
  private static final String GREEN = "008000";
  private static final String RED = "FF0000";
  private static final String GREY = "808080";
  private static final String WHITE = "FFFFFF";
  private static final String BLACK = "000000";
  private static final String FOREST_DARK_GREEN = "006400";
  private static final String PARK_DARK_ORANGE = "B34700";
  private static final String WINTER_DARK_BLUE = "00008B";

  // Фиксированное время генерации, чтобы метаданные были предсказуемы.
  private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-05-02T10:00:00Z"), ZoneId.of("UTC"));

  @TempDir
  Path tempDir;

  private final RatingExcelGeneratorService generator = new RatingExcelGeneratorService(CLOCK);

  // ---------- структура листа ----------

  // Заголовки идут в заданном порядке: номер, фамилия, имя, разряд — в начале; «Ранг предыдущих стартов» (M), «Ранг
  // соревнования участника» (N), «Текущий ранг без приведения к 100» (O), детали расчёта Ri (P–S: первый множитель,
  // Rсор, «Средний разряд группы», третий множитель) и «ID участника» (T) — в конце.
  @Test
  void headerRowHasShortTitlesWithWindowColumnAtTheEnd() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))));

    try (XSSFWorkbook workbook = open(file)) {
      assertEquals(HEADERS, rowValues(workbook.getSheet("Мужчины").getRow(0)));
    }
  }

  // Колонка N «Текущий ранг без приведения к 100» хранит ТР до нормировки: лидер листа имеет ТР 100, а сырой ТР — 101,5.
  @Test
  void rawRankBeforeNormalizationIsWrittenBeforeIdColumn() throws IOException {
    RatingEntry leader = male("a", "Алексеев", "100").withRawCurrentRank(new BigDecimal("101.5"));
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(leader)));

    try (XSSFWorkbook workbook = open(file)) {
      Row row = workbook.getSheet("Мужчины").getRow(1);
      assertEquals(100.0, row.getCell(RANK).getNumericCellValue(), 1e-9);
      assertEquals(101.5, row.getCell(RAW_RANK).getNumericCellValue(), 1e-9);
    }
  }

  // Первая строка закреплена, а также первые три столбца (номер, фамилия, имя): freezePane(колонки=3, строки=1).
  @Test
  void firstRowAndFirstThreeColumnsAreFrozen() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertTrue(sheet.getPaneInformation().isFreezePane());
      assertEquals(1, sheet.getPaneInformation().getHorizontalSplitPosition());
      assertEquals(3, sheet.getPaneInformation().getVerticalSplitPosition());
    }
  }

  // Фильтр включён на весь диапазон таблицы: строки 1..N+1 и столбцы A..T (20 столбцов, включая детали расчёта).
  // Для 3 участников диапазон A1:R4 (заголовок + 3 строки).
  @Test
  void autoFilterCoversHeaderAndAllRowsOfTheSheet() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST,
        List.of(male("a", "Алексеев", "80"), male("x", "Хромов", "60"), male("b", "Беляев", "20"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      String filterRef = ((org.apache.poi.xssf.usermodel.XSSFSheet) sheet).getCTWorksheet()
          .getAutoFilter().getRef();
      assertEquals("A1:T4", filterRef);
    }
  }

  // Строки отсортированы по рангу по убыванию: лидер (80) — первый, его номер места 1.
  @Test
  void rowsAreSortedByRankDescendingWithPlaceNumbers() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST,
        List.of(male("b", "Беляев", "20"), male("a", "Алексеев", "80"), male("x", "Хромов", "60"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals(List.of("Алексеев", "Хромов", "Беляев"), lastNamesOf(sheet));
      assertEquals(1.0, sheet.getRow(1).getCell(PLACE).getNumericCellValue());
      assertEquals(3.0, sheet.getRow(3).getCell(PLACE).getNumericCellValue());
    }
  }

  // Колонка «Разряд» (D) заполняется из протокола так же, как команда: КМС пишется текстом «КМС», без разряда — пустая ячейка.
  @Test
  void sportRankIsWrittenAfterFirstName() throws IOException {
    RatingEntry withRank = new RatingEntry("a", "Иван", "Алексеев", 2005, "Лидер", SportRank.KMS,
        AgeGenderGroup.M21, new BigDecimal("80"), null, List.of(), null, null);
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(withRank, male("x", "Хромов", "60"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals("КМС", sheet.getRow(1).getCell(SPORT_RANK).getStringCellValue());
      assertTrue(isBlank(sheet.getRow(2), SPORT_RANK));
    }
  }

  // Столбец ID участника содержит id участника; он стоит последним, после колонок Ri, ТР без нормировки и деталей расчёта.
  @Test
  void participantIdIsWrittenAsLastColumn() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(male("ab12", "Алексеев", "80"))));

    try (XSSFWorkbook workbook = open(file)) {
      assertEquals("ab12", workbook.getSheet("Мужчины").getRow(1).getCell(ID).getStringCellValue());
    }
  }

  //   колонка «Ранг предыдущих стартов» — одна ячейка на участника: прошлые старты окна (без текущего) через «; » в формате «Ri х k».
  // Ri 80 × k 0,99; Ri 60,5 × k 0,98; пропуск старта = 0,00 × k 0,97. Ri и коэффициент округляются до двух знаков.
  @Test
  void windowWeightedRanksAreWrittenAsOneCellPerParticipant() throws IOException {
    RatingEntry entry = male("a", "Алексеев", "80").withPreviousWindowRanks(List.of(
        new WindowRank(new BigDecimal("80"), new BigDecimal("0.99")),
        new WindowRank(new BigDecimal("60.5"), new BigDecimal("0.98")),
        new WindowRank(BigDecimal.ZERO, new BigDecimal("0.97"))));
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(entry)));

    try (XSSFWorkbook workbook = open(file)) {
      assertEquals("80.00х0.99; 60.50х0.98; 0.00х0.97",
          workbook.getSheet("Мужчины").getRow(1).getCell(WINDOW_RANKS).getStringCellValue());
    }
  }

  // Детали расчёта пишутся между «Текущий ранг без приведения к 100» и «ID участника».
  // Участник «a» (финишёр): первый множитель 0,947612 → 0,9476 (округление до 4 знаков); Rсор 82,4;
  // третий множитель 1 − 0,075 = 0,925.
  // Участник «x» (Rсор из таблицы): первый множитель 0,8571; третий множитель 1 − 0,15 = 0,85.
  @Test
  void rankCalculationDetailsAreWrittenBeforeIdColumn() throws IOException {
    RatingEntry runner = male("a", "Алексеев", "80").withCalculationDetails(new RankCalculationDetails(
        new BigDecimal("0.947612"), new BigDecimal("82.4"), new BigDecimal("0.925")));
    RatingEntry tableRank = male("x", "Хромов", "60").withCalculationDetails(new RankCalculationDetails(
        new BigDecimal("0.8571"), new BigDecimal("30"), new BigDecimal("0.85")));
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(runner, tableRank)));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      Row first = sheet.getRow(1);
      assertEquals(0.9476, first.getCell(TIME_RATIO).getNumericCellValue(), 1e-9);
      assertEquals(82.4, first.getCell(COMPARATIVE_RANK).getNumericCellValue(), 1e-9);
      assertEquals(0.925, first.getCell(PLACE_MULTIPLIER).getNumericCellValue(), 1e-9);
      Row second = sheet.getRow(2);
      assertEquals(0.8571, second.getCell(TIME_RATIO).getNumericCellValue(), 1e-9);
      assertEquals(0.85, second.getCell(PLACE_MULTIPLIER).getNumericCellValue(), 1e-9);
      assertEquals("x", second.getCell(ID).getStringCellValue());
    }
  }

  @Test
  void competitionRankIsWrittenToCacheColumnBeforeId() throws IOException {
    RatingEntry withRi = new RatingEntry("a", "Имя", "Алексеев", 2000, "Лидер", AgeGenderGroup.M18,
        new BigDecimal("80"), new BigDecimal("45.678"));
    RatingEntry withoutRi = new RatingEntry("x", "Имя", "Хромов", 2000, "Лидер", AgeGenderGroup.M18,
        new BigDecimal("60"));
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(withRi, withoutRi)));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals(45.68, sheet.getRow(1).getCell(COMPETITION_RANK).getNumericCellValue(), 0.0001);
      assertEquals(CellType.BLANK, sheet.getRow(2).getCell(COMPETITION_RANK).getCellType());
    }
  }

  // Округление ранга до сотых: 33,3333 → 33,33 — хранится и отображается с двумя знаками.
  @Test
  void rankIsStoredWithTwoDecimals() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST,
        List.of(male("a", "Алексеев", "33.3333"))));

    try (XSSFWorkbook workbook = open(file)) {
      Cell rank = workbook.getSheet("Мужчины").getRow(1).getCell(RANK);
      assertEquals(33.33, rank.getNumericCellValue(), 1e-9);
      assertEquals("0.00", rank.getCellStyle().getDataFormatString());
    }
  }

  // Колонка «Средний разряд группы» стоит сразу за «Rсор» и берёт средний балл разрядов группы участника из протокола
  // (M21: 30,00). Группа без стартовавших в протоколе (M35) — ячейка пустая.
  @Test
  void groupAverageSportRankIsWrittenAfterComparativeRank() throws IOException {
    RatingEntry runner = male("a", "Алексеев", "80");
    RatingEntry otherGroup = new RatingEntry("x", "Иван", "Хромов", 2005, "Лидер", AgeGenderGroup.M35,
        new BigDecimal("60"));
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(runner, otherGroup)),
        Map.of(AgeGenderGroup.M21, new BigDecimal("30.00")));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals(30.0, sheet.getRow(1).getCell(GROUP_AVERAGE_SPORT_RANK).getNumericCellValue(), 1e-9);
      assertTrue(isBlank(sheet.getRow(2), GROUP_AVERAGE_SPORT_RANK));
    }
  }

  // Пустой год рождения не записывается в ячейку.
  @Test
  void unknownBirthYearLeavesCellEmpty() throws IOException {
    RatingEntry noYear = new RatingEntry("a", "Иван", "Алексеев", null, "Лидер", AgeGenderGroup.M21, new BigDecimal("80"));
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(noYear)));

    try (XSSFWorkbook workbook = open(file)) {
      Cell birthYear = workbook.getSheet("Мужчины").getRow(1).getCell(BIRTH_YEAR);
      assertTrue(birthYear == null || birthYear.getCellType() == CellType.BLANK);
    }
  }

  // Лист без участников одного пола содержит только заголовок; файл всё равно записывается.
  @Test
  void emptyFemaleSheetContainsOnlyHeader() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet female = workbook.getSheet("Женщины");
      assertEquals(0, female.getLastRowNum());
      assertEquals(HEADERS, rowValues(female.getRow(0)));
    }
  }

  // ---------- изменения относительно предыдущего ранга ----------

  // Первый ранг: предыдущего нет, поэтому четыре столбца «Пред.» и «Изм.» пусты у всех участников.
  @Test
  void firstRatingLeavesPreviousColumnsEmpty() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST,
        List.of(male("a", "Алексеев", "80"), male("x", "Хромов", "60"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      for (int index = 1; index <= 2; index++) {
        for (int column = PREVIOUS_RANK; column <= PLACE_CHANGE; column++) {
          assertTrue(isBlank(sheet.getRow(index), column), "Столбец " + column + " должен быть пуст");
        }
      }
    }
  }

  // Пример расчёта (мужчины). Предыдущий ранг: Хромов 70 (1 место), Алексеев 50 (2), Беляев 30 (3).
  // Текущий ранг: Алексеев 80 (1), Хромов 60 (2), Беляев 20 (3).
  // Алексеев: пред. ранг 50, изменение 80 − 50 = +30,00; пред. место 2, изменение места 2 − 1 = +1.
  // Хромов: пред. ранг 70, изменение 60 − 70 = −10,00; пред. место 1, изменение места 1 − 2 = −1.
  // Беляев: пред. ранг 30, изменение 20 − 30 = −10,00; пред. место 3, изменение места 3 − 3 = 0 → «-».
  @Test
  void previousRankAndPlaceAreTakenFromPreviousRatingAndChangesComputed() throws IOException {
    RatingSheets previous = RatingSheets.of(RatingSeries.FOREST,
        List.of(male("x", "Хромов", "70"), male("a", "Алексеев", "50"), male("b", "Беляев", "30")));
    RatingSheets current = RatingSheets.of(RatingSeries.FOREST,
        List.of(male("a", "Алексеев", "80"), male("x", "Хромов", "60"), male("b", "Беляев", "20")));

    Path file = generateWithPrevious(current, previous);

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertRow(sheet.getRow(1), 80, 50, 30, 2, 1);
      assertRow(sheet.getRow(2), 60, 70, -10, 1, -1);
      assertRow(sheet.getRow(3), 20, 30, -10, 3, 0);
    }
  }

  // Предыдущий ранг сопоставляется по id участника и пол: участник другого пола не учитывается.
  // Новый участник (Громов, id «n») не был в предыдущем ранге — его столбцы «Пред.» и «Изм.» пусты.
  @Test
  void newParticipantHasNoPreviousValues() throws IOException {
    RatingSheets previous = RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "50")));
    RatingSheets current = RatingSheets.of(RatingSeries.FOREST,
        List.of(male("a", "Алексеев", "80"), male("n", "Громов", "10")));

    Path file = generateWithPrevious(current, previous);

    try (XSSFWorkbook workbook = open(file)) {
      Row newcomer = workbook.getSheet("Мужчины").getRow(2);
      assertEquals("Громов", newcomer.getCell(LAST_NAME).getStringCellValue());
      for (int column = PREVIOUS_RANK; column <= PLACE_CHANGE; column++) {
        assertTrue(isBlank(newcomer, column), "Столбец " + column + " должен быть пуст у нового участника");
      }
    }
  }

  // Имя и фамилия сопоставляются без учёта регистра, но в файл пишутся с одной заглавной буквой:
  // «КОНДРАТОВ» → «Кондратов», «виктор» → «Виктор». Регистр в данных участника не влияет на расчёт.
  @Test
  void lastAndFirstNameAreWrittenWithSingleCapitalLetter() throws IOException {
    RatingEntry entry = new RatingEntry("k", "ВИКТОР", "КОНДРАТОВ", 1980, "Лидер", AgeGenderGroup.M21,
        new BigDecimal("50"));
    RatingEntry lowercase = new RatingEntry("l", "анна", "петрова", 1990, "Лидер", AgeGenderGroup.M21,
        new BigDecimal("40"));
    RatingSheets current = RatingSheets.of(RatingSeries.FOREST, List.of(entry, lowercase));

    Path file = generateWithPrevious(current, RatingSheets.of(RatingSeries.FOREST, List.of()));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals("Кондратов", sheet.getRow(1).getCell(LAST_NAME).getStringCellValue());
      assertEquals("Виктор", sheet.getRow(1).getCell(FIRST_NAME).getStringCellValue());
      assertEquals("Петрова", sheet.getRow(2).getCell(LAST_NAME).getStringCellValue());
      assertEquals("Анна", sheet.getRow(2).getCell(FIRST_NAME).getStringCellValue());
    }
  }

  // Изменение ранга: знак «+» и два знака после запятой, при этом формат отображает знак.
  @Test
  void rankChangeUsesSignedTwoDecimalFormat() throws IOException {
    Path file = generateWithPrevious(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "50"))));

    try (XSSFWorkbook workbook = open(file)) {
      Cell change = workbook.getSheet("Мужчины").getRow(1).getCell(RANK_CHANGE);
      assertEquals(RANK_CHANGE_FORMAT, change.getCellStyle().getDataFormatString());
    }
  }

  // Изменение места: формат «+0;-0;"-"» — при нулевом изменении показывается «-».
  @Test
  void placeChangeUsesSignedFormatWithDashForZero() throws IOException {
    Path file = generateWithPrevious(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "50"))));

    try (XSSFWorkbook workbook = open(file)) {
      Cell change = workbook.getSheet("Мужчины").getRow(1).getCell(PLACE_CHANGE);
      assertEquals(PLACE_CHANGE_FORMAT, change.getCellStyle().getDataFormatString());
    }
  }

  // Цвет изменения ранга: рост (+30) — зелёный, падение (−10) — красный, без изменения (0) — серый.
  @Test
  void rankChangeColorIsGreenForGrowthRedForFallAndGreyForZero() throws IOException {
    RatingSheets previous = RatingSheets.of(RatingSeries.FOREST,
        List.of(male("x", "Хромов", "70"), male("a", "Алексеев", "50"), male("b", "Беляев", "20")));
    RatingSheets current = RatingSheets.of(RatingSeries.FOREST,
        List.of(male("a", "Алексеев", "80"), male("x", "Хромов", "60"), male("b", "Беляев", "20")));

    Path file = generateWithPrevious(current, previous);

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals(GREEN, fontColor(workbook, sheet.getRow(1).getCell(RANK_CHANGE)));
      assertEquals(RED, fontColor(workbook, sheet.getRow(2).getCell(RANK_CHANGE)));
      assertEquals(GREY, fontColor(workbook, sheet.getRow(3).getCell(RANK_CHANGE)));
    }
  }

  // Цвет изменения места: рост места (+1) — зелёный, падение (−1) — красный, без изменения — серый.
  @Test
  void placeChangeColorIsGreenForImprovementRedForDropAndGreyForZero() throws IOException {
    RatingSheets previous = RatingSheets.of(RatingSeries.FOREST,
        List.of(male("x", "Хромов", "70"), male("a", "Алексеев", "50"), male("b", "Беляев", "30")));
    RatingSheets current = RatingSheets.of(RatingSeries.FOREST,
        List.of(male("a", "Алексеев", "80"), male("x", "Хромов", "60"), male("b", "Беляев", "20")));

    Path file = generateWithPrevious(current, previous);

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals(GREEN, fontColor(workbook, sheet.getRow(1).getCell(PLACE_CHANGE)));
      assertEquals(RED, fontColor(workbook, sheet.getRow(2).getCell(PLACE_CHANGE)));
      assertEquals(GREY, fontColor(workbook, sheet.getRow(3).getCell(PLACE_CHANGE)));
    }
  }

  // ---------- градиент столбца «Текущий ранг» ----------

  // Лидер листа FOREST — тёмно-зелёный (#006400) с белым текстом; последний — белый (#FFFFFF) с чёрным текстом.
  // Три участника: t = (место − 1) / (N − 1). Место 2: t = 1/2 = 0,5, цвет = (0 + 255·0,5; 100 + 155·0,5; 0 + 255·0,5)
  // = (127,5; 177,5; 127,5) → округление (128; 178; 128) = #80B280; при t ≥ 0,5 текст чёрный.
  @Test
  void rankGradientGoesFromDarkGreenLeaderToWhiteLastPlace() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST,
        List.of(male("a", "Алексеев", "80"), male("x", "Хромов", "60"), male("b", "Беляев", "20"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals(FOREST_DARK_GREEN, fill(workbook, sheet.getRow(1).getCell(RANK)));
      assertEquals(WHITE, fill(workbook, sheet.getRow(3).getCell(RANK)));
      assertEquals("80B280", fill(workbook, sheet.getRow(2).getCell(RANK)));
      assertEquals(WHITE, fontColor(workbook, sheet.getRow(1).getCell(RANK)));
      assertEquals(BLACK, fontColor(workbook, sheet.getRow(2).getCell(RANK)));
      assertEquals(BLACK, fontColor(workbook, sheet.getRow(3).getCell(RANK)));
    }
  }

  // Пять участников: место 2 даёт t = 1/4 = 0,25 → цвет (0 + 255·0,25; 100 + 155·0,25; 0 + 255·0,25)
  // = (63,75; 138,75; 63,75) → (64; 139; 64) = #408B40, текст белый (t < 0,5).
  // Место 3 даёт t = 0,5 — текст уже чёрный.
  @Test
  void rankTextIsWhiteInUpperHalfOfGradientAndBlackFromMiddle() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(
        male("a", "Алексеев", "100"), male("b", "Беляев", "90"), male("c", "Васильев", "80"),
        male("d", "Громов", "70"), male("e", "Дмитриев", "60"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals("408B40", fill(workbook, sheet.getRow(2).getCell(RANK)));
      assertEquals(WHITE, fontColor(workbook, sheet.getRow(2).getCell(RANK)));
      assertEquals(BLACK, fontColor(workbook, sheet.getRow(3).getCell(RANK)));
    }
  }

  // Лидер PARK — тёмно-оранжевый (#B34700).
  @Test
  void parkLeaderIsDarkOrange() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.PARK, List.of(male("a", "Алексеев", "80"))));

    try (XSSFWorkbook workbook = open(file)) {
      assertEquals(PARK_DARK_ORANGE, fill(workbook, workbook.getSheet("Мужчины").getRow(1).getCell(RANK)));
    }
  }

  // Лидер WINTER — тёмно-синий (#00008B).
  @Test
  void winterLeaderIsDarkBlue() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.WINTER, List.of(male("a", "Алексеев", "80"))));

    try (XSSFWorkbook workbook = open(file)) {
      assertEquals(WINTER_DARK_BLUE, fill(workbook, workbook.getSheet("Мужчины").getRow(1).getCell(RANK)));
    }
  }

  // Единственный участник листа (N = 1): t = 0, без деления на ноль — цвет лидера.
  @Test
  void singleParticipantGetsLeaderColorWithoutDivisionByZero() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))));

    try (XSSFWorkbook workbook = open(file)) {
      assertEquals(FOREST_DARK_GREEN, fill(workbook, workbook.getSheet("Мужчины").getRow(1).getCell(RANK)));
    }
  }

  // ---------- метаданные и ошибки ----------

  // Метаданные: зачёт и признак «первый ранг» для предыдущего файла.
  @Test
  void metadataSheetContainsSeriesAndFirstRatingMarker() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet metadata = workbook.getSheet("Метаданные");
      assertEquals("FOREST", metadataValue(metadata, "Зачёт"));
      assertEquals("отсутствует (первый ранг)", metadataValue(metadata, "Файл предыдущего ранга"));
    }
  }

  // Прошедшие старты окна не пишутся на лист «Метаданные»: в файле только общие параметры соревнования.
  @Test
  void windowStartsAreNotListedInMetadata() throws IOException {
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of()),
        eventDirectory(), null, protocolFile(), List.of(),
        List.of(new WindowStart("20260502_Онежская_весна", new BigDecimal("1.00")),
            new WindowStart("20260420_Старт", new BigDecimal("0.99"))));

    try (XSSFWorkbook workbook = open(generator.generateRatingFile(request))) {
      Sheet metadata = workbook.getSheet("Метаданные");
      assertFalse(hasLabel(metadata, "20260502_Онежская_весна"));
      assertFalse(hasLabel(metadata, "20260420_Старт"));
    }
  }

  // Общие параметры соревнования пишутся на «Метаданные» сразу после «Файл предыдущего ранга», в переданном порядке.
  @Test
  void commonParametersAreListedRightAfterPreviousRatingFile() throws IOException {
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of()),
        eventDirectory(), null, protocolFile(), List.of(), List.of(),
        List.of(new RatingParameter("Коэффициент статуса", "0.85"), new RatingParameter("Тип старта", "раздельный")));

    try (XSSFWorkbook workbook = open(generator.generateRatingFile(request))) {
      Sheet metadata = workbook.getSheet("Метаданные");
      int previousRow = rowIndexOf(metadata, "Файл предыдущего ранга");
      assertEquals("Коэффициент статуса", metadata.getRow(previousRow + 1).getCell(0).getStringCellValue());
      assertEquals("0.85", metadata.getRow(previousRow + 1).getCell(1).getStringCellValue());
      assertEquals("Тип старта", metadata.getRow(previousRow + 2).getCell(0).getStringCellValue());
      assertEquals("раздельный", metadata.getRow(previousRow + 2).getCell(1).getStringCellValue());
    }
  }

  // Предыдущий ранг другого зачёта: файл нельзя использовать для расчёта, сообщение называет оба зачёта.
  @Test
  void previousRatingOfAnotherSeriesIsRejectedWithBothSeriesNamed() {
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.PARK, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "50"))),
        eventDirectory(), previousFile(), protocolFile());

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> generator.generateRatingFile(request));

    assertTrue(exception.getMessage().contains("FOREST") && exception.getMessage().contains("PARK"),
        exception.getMessage());
  }

  // Проигнорированные результаты протокола дублируются на листе «Метаданные»: каждое сообщение — отдельной строкой.
  @Test
  void ignoredResultsAreListedInMetadataSheet() throws IOException {
    String message = "Протокол «20260502 Онежская весна классика.pdf»: результат проигнорирован. Участник Кобкина Алиса"
        + " с годом рождения 2014 не может выступать в группе Ж10 в 2026 году: допустим 2015 год рождения и младше";
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of()),
        eventDirectory(), null, protocolFile(), List.of(message));

    Path file = generator.generateRatingFile(request);

    try (XSSFWorkbook workbook = open(file)) {
      assertEquals(message, metadataValue(workbook.getSheet("Метаданные"), "Проигнорированный результат"));
    }
  }

  // Пустой ранг: нечего записывать — понятная ошибка на русском языке.
  @Test
  void emptyRatingIsRejectedWithRussianMessage() {
    RatingFileRequest request = new RatingFileRequest(RatingSheets.of(RatingSeries.FOREST, List.of()),
        RatingSheets.of(RatingSeries.FOREST, List.of()), eventDirectory(), null, protocolFile());

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> generator.generateRatingFile(request));

    assertTrue(exception.getMessage().contains("пуст"), exception.getMessage());
  }

  // Папка без даты в имени: файл назвать нельзя, сообщение объясняет формат ГГГГММДД_.
  @Test
  void targetDirectoryWithoutDateIsRejected() throws IOException {
    Path folder = Files.createDirectories(tempDir.resolve("Без_даты"));
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of()), folder, null, protocolFile());

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> generator.generateRatingFile(request));

    assertTrue(exception.getMessage().contains("ГГГГММДД_"), exception.getMessage());
  }

  // Файл предыдущего ранга указан, но не существует: ошибка на русском языке с путём.
  @Test
  void missingPreviousRatingFileIsRejected() {
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "50"))),
        eventDirectory(), tempDir.resolve("нет_такого.xlsx"), protocolFile());

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> generator.generateRatingFile(request));

    assertTrue(exception.getMessage().contains("Файл предыдущего ранга не найден"), exception.getMessage());
  }

  // ---------- вспомогательные методы ----------

  private Path generateFirstRating(RatingSheets current) {
    return generateFirstRating(current, Map.of());
  }

  private Path generateFirstRating(RatingSheets current, Map<AgeGenderGroup, BigDecimal> groupAverageSportRanks) {
    return generator.generateRatingFile(new RatingFileRequest(current,
        RatingSheets.of(current.series(), List.of()), eventDirectory(), null, protocolFile(), List.of(), List.of(),
        List.of(), groupAverageSportRanks));
  }

  private Path generateWithPrevious(RatingSheets current, RatingSheets previous) {
    return generator.generateRatingFile(new RatingFileRequest(current, previous, eventDirectory(),
        previousFile(), protocolFile()));
  }

  private Path eventDirectory() {
    try {
      return Files.createDirectories(tempDir.resolve("20260502_Онежская_весна"));
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  private Path protocolFile() {
    return eventDirectory().resolve("20260502 Онежская весна.pdf");
  }

  private Path previousFile() {
    try {
      Path file = tempDir.resolve("20260501_ранг.xlsx");
      if (!Files.exists(file)) {
        Files.createFile(file);
      }
      return file;
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  private static RatingEntry male(String id, String lastName, String rank) {
    return new RatingEntry(id, "Иван", lastName, 2005, "Лидер", AgeGenderGroup.M21, new BigDecimal(rank));
  }

  private static XSSFWorkbook open(Path file) throws IOException {
    try (InputStream in = Files.newInputStream(file)) {
      return new XSSFWorkbook(in);
    }
  }

  private static void assertRow(Row row, int rank, int previousRank, int rankChange, int previousPlace,
      int placeChange) {
    assertEquals(rank, row.getCell(RANK).getNumericCellValue(), 1e-9, "Ранг");
    assertEquals(previousRank, row.getCell(PREVIOUS_RANK).getNumericCellValue(), 1e-9, "Пред. ранг");
    assertEquals(rankChange, row.getCell(RANK_CHANGE).getNumericCellValue(), 1e-9, "Изм. ранга");
    assertEquals(previousPlace, row.getCell(PREVIOUS_PLACE).getNumericCellValue(), 1e-9, "Пред. место");
    assertEquals(placeChange, row.getCell(PLACE_CHANGE).getNumericCellValue(), 1e-9, "Изм. места");
  }

  private static List<String> lastNamesOf(Sheet sheet) {
    return java.util.stream.IntStream.rangeClosed(1, sheet.getLastRowNum())
        .mapToObj(index -> sheet.getRow(index).getCell(LAST_NAME).getStringCellValue())
        .toList();
  }

  private static List<String> rowValues(Row row) {
    return java.util.stream.IntStream.range(0, row.getLastCellNum())
        .mapToObj(column -> row.getCell(column).getStringCellValue())
        .toList();
  }

  private static String metadataValue(Sheet metadata, String label) {
    return metadata.getRow(rowIndexOf(metadata, label)).getCell(1).getStringCellValue();
  }

  private static int rowIndexOf(Sheet metadata, String label) {
    for (int index = 0; index <= metadata.getLastRowNum(); index++) {
      Row row = metadata.getRow(index);
      if (row.getCell(0).getStringCellValue().equals(label)) {
        return index;
      }
    }
    throw new AssertionError("В метаданных нет строки «" + label + "»");
  }

  private static boolean hasLabel(Sheet metadata, String label) {
    for (int index = 0; index <= metadata.getLastRowNum(); index++) {
      Row row = metadata.getRow(index);
      if (row != null && row.getCell(0) != null && row.getCell(0).getStringCellValue().equals(label)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isBlank(Row row, int column) {
    Cell cell = row.getCell(column);
    return cell == null || cell.getCellType() == CellType.BLANK;
  }

  private static String fill(XSSFWorkbook workbook, Cell cell) {
    XSSFColor color = ((XSSFCellStyle) cell.getCellStyle()).getFillForegroundXSSFColor();
    return color.getARGBHex().substring(2);
  }

  private static String fontColor(XSSFWorkbook workbook, Cell cell) {
    XSSFFont font = (XSSFFont) workbook.getFontAt(cell.getCellStyle().getFontIndex());
    return font.getXSSFColor().getARGBHex().substring(2);
  }
}
