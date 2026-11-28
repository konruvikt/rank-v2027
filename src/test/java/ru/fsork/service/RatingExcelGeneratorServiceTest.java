package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.BorderStyle;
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
import ru.fsork.dto.Competition;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RankCalculationDetails;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingFileRequest;
import ru.fsork.dto.RatingParameter;
import ru.fsork.dto.RatingTable;
import ru.fsork.dto.StartType;
import ru.fsork.dto.WindowStart;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.SportRank;
import ru.fsork.dto.WindowRank;

class RatingExcelGeneratorServiceTest {

  private static final List<String> HEADERS = List.of(
      "Фамилия", "Имя", "Год рождения", "Разряд", "Команда", "Группа", "Текущий ранг", "Пред. ранг", "Изм. ранга",
      "Место", "Пред. место", "Изм. места", "Ранг этого соревнования участника", "Ранг предыдущих стартов",
      "Текущий ранг без приведения к 100", "t_сравнит / t_участника", "Rсор", "Средний разряд группы",
      "1 − k × ((S − 1) / (N − 1))", "ID участника");
  private static final int LAST_NAME = 0;
  private static final int FIRST_NAME = 1;
  private static final int BIRTH_YEAR = 2;
  private static final int SPORT_RANK = 3;
  private static final int GROUP = 5;
  private static final int RANK = 6;
  private static final int PREVIOUS_RANK = 7;
  private static final int RANK_CHANGE = 8;
  private static final int PLACE = 9;
  private static final int PREVIOUS_PLACE = 10;
  private static final int PLACE_CHANGE = 11;
  private static final int COMPETITION_RANK = 12;
  private static final int WINDOW_RANKS = 13;
  private static final int RAW_RANK = 14;
  private static final int TIME_RATIO = 15;
  private static final int COMPARATIVE_RANK = 16;
  private static final int GROUP_AVERAGE_SPORT_RANK = 17;
  private static final int PLACE_MULTIPLIER = 18;
  private static final int ID = 19;
  private static final List<Integer> PREVIOUS_COLUMNS =
      List.of(PREVIOUS_RANK, RANK_CHANGE, PREVIOUS_PLACE, PLACE_CHANGE);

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

  // Заголовки идут в заданном порядке: фамилия, имя, год рождения, разряд; место («Место») — после «Изм. ранга»;
  // затем «Ранг этого соревнования участника» (M), «Ранг предыдущих стартов» (N), «Текущий ранг без приведения к 100»
  // (O), детали расчёта Ri (P–S: t_сравнит / t_участника, Rсор, «Средний разряд группы», 1 − k × ...) и «ID участника» (T).
  @Test
  void headerRowHasShortTitlesWithWindowColumnAtTheEnd() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))));

    try (XSSFWorkbook workbook = open(file)) {
      assertEquals(HEADERS, rowValues(workbook.getSheet("Мужчины").getRow(0)));
    }
  }

  // Колонка «Текущий ранг без приведения к 100» хранит ТР до нормировки: лидер листа имеет ТР 100, а сырой ТР — 101,5.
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

  // Первая строка закреплена, а также первые три столбца (фамилия, имя, год рождения): freezePane(колонки=3, строки=1).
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
  // Для 3 участников диапазон A1:T4 (заголовок + 3 строки).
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
  void sportRankIsWrittenAfterBirthYear() throws IOException {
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

  // Сквозной сценарий: ранг считается по протоколу (CurrentRankUpdateService), затем пишется файл.
  // Группа M21: a и c финишировали, b не стартовал. Средний разряд группы — 30,00 и пишется только a и c
  // (их Ri рассчитан в этом старте). b остаётся в листе из предыдущего ранга, но его ячейка пустая.
  // История окна (3 старта, коэффициенты 1 / 0,75 / 0,5, доля лучших 0,5): ТР b = (75 + 50) / 2 = 62,50 > 0,
  // поэтому b не исключается из листа.
  @Test
  void groupAverageSportRankIsWrittenOnlyForParticipantsOfThisStartInGeneratedFile() throws IOException {
    RatingSheets previous = RatingSheets.of(RatingSeries.FOREST, List.of(
        new RatingEntry("a", "Иван", "Алексеев", 2005, "Лидер", AgeGenderGroup.M21, new BigDecimal("80")),
        new RatingEntry("b", "Иван", "Борисов", 2005, "Лидер", AgeGenderGroup.M21, new BigDecimal("50")),
        new RatingEntry("c", "Иван", "Волков", 2005, "Лидер", AgeGenderGroup.M21, new BigDecimal("60"))));
    List<RatingSheets> history = List.of(historyStart(), historyStart());
    CompetitionProtocol protocol = new CompetitionProtocol(
        new Competition("Тестовые соревнования", LocalDate.of(2026, 1, 1), StartType.SEPARATE, RatingSeries.FOREST,
            CompetitionLevel.KARELIA_CLUB_CUP),
        List.of(new GroupResults(AgeGenderGroup.M21, List.of(
            finishedParticipant("a", 1, 600),
            finishedParticipant("c", 2, 650),
            new ParticipantResult("b", "Иван", "Борисов", 2005, "Лидер", ParticipantStatus.DID_NOT_START, null,
                null)))));
    RatingSheets updated = new CurrentRankUpdateService(
        new RatingWindowCalculator(3, new BigDecimal("0.5"), new BigDecimal("0.5")))
        .update(protocol, previous, history);

    Path file = generateFirstRating(updated, Map.of(AgeGenderGroup.M21, new BigDecimal("30.00")));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals(30.0, sheet.getRow(rowOf(sheet, "a")).getCell(GROUP_AVERAGE_SPORT_RANK).getNumericCellValue(), 1e-9);
      assertEquals(30.0, sheet.getRow(rowOf(sheet, "c")).getCell(GROUP_AVERAGE_SPORT_RANK).getNumericCellValue(), 1e-9);
      assertTrue(isBlank(sheet.getRow(rowOf(sheet, "b")), GROUP_AVERAGE_SPORT_RANK),
          "не стартовавший b не должен получать средний разряд группы");
    }
  }

  private static RatingSheets historyStart() {
    return RatingSheets.of(RatingSeries.FOREST, List.of(
        new RatingEntry("a", "Иван", "Алексеев", 2005, "Лидер", AgeGenderGroup.M21, new BigDecimal("100"),
            new BigDecimal("100")),
        new RatingEntry("b", "Иван", "Борисов", 2005, "Лидер", AgeGenderGroup.M21, new BigDecimal("100"),
            new BigDecimal("100")),
        new RatingEntry("c", "Иван", "Волков", 2005, "Лидер", AgeGenderGroup.M21, new BigDecimal("100"),
            new BigDecimal("100"))));
  }

  private static ParticipantResult finishedParticipant(String id, int place, long seconds) {
    return new ParticipantResult(id, "Иван", "Иванов", 2005, "Лидер", ParticipantStatus.FINISHED, place,
        Duration.ofSeconds(seconds));
  }

  private static int rowOf(Sheet sheet, String participantId) {
    for (int index = 1; index <= sheet.getLastRowNum(); index++) {
      Row row = sheet.getRow(index);
      if (row != null && participantId.equals(textOf(row.getCell(RatingColumn.PARTICIPANT_ID.ordinal())))) {
        return index;
      }
    }
    throw new AssertionError("В листе нет участника " + participantId);
  }

  private static String textOf(Cell cell) {
    return cell == null ? "" : cell.getStringCellValue();
  }

  // Колонка «Средний разряд группы» стоит сразу за «Rсор» и берёт средний балл разрядов группы участника из протокола
  // (M21: 30,00). Пишется только участникам, принявшим участие в этом старте (у них есть расчёт Ri в calculationDetails).
  // Не стартовавший участник M21 имеет «Rсор» 0,00 без расчёта Ri — ячейка среднего разряда пустая;
  // группа M35 без стартовавших в протоколе — ячейка пустая.
  @Test
  void groupAverageSportRankIsWrittenOnlyForParticipantsOfThisStart() throws IOException {
    RatingEntry runner = new RatingEntry("a", "Иван", "Алексеев", 2005, "Лидер", AgeGenderGroup.M21,
        new BigDecimal("80"), new BigDecimal("80"))
        .withCalculationDetails(new RankCalculationDetails(BigDecimal.ONE, new BigDecimal("80"), BigDecimal.ONE));
    RatingEntry notStarted = new RatingEntry("b", "Иван", "Петров", 2005, "Лидер", AgeGenderGroup.M21,
        new BigDecimal("70"), BigDecimal.ZERO);
    RatingEntry otherGroup = new RatingEntry("x", "Иван", "Хромов", 2005, "Лидер", AgeGenderGroup.M35,
        new BigDecimal("60"));
    Path file = generateFirstRating(
        RatingSheets.of(RatingSeries.FOREST, List.of(runner, notStarted, otherGroup)),
        Map.of(AgeGenderGroup.M21, new BigDecimal("30.00")));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      assertEquals(30.0, sheet.getRow(1).getCell(GROUP_AVERAGE_SPORT_RANK).getNumericCellValue(), 1e-9);
      assertTrue(isBlank(sheet.getRow(2), GROUP_AVERAGE_SPORT_RANK));
      assertTrue(isBlank(sheet.getRow(3), GROUP_AVERAGE_SPORT_RANK));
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
        for (int column : PREVIOUS_COLUMNS) {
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
      for (int column : PREVIOUS_COLUMNS) {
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

  // ---------- разделитель и группы ----------

  // Разделитель: жирная верхняя граница во всех столбцах таблицы перед первым участником с рангом ниже 50.
  // Сортировка по рангу: 80 (строка 1), 50 (строка 2), 49,99 (строка 3), 20 (строка 4). Ранг 50,00 не ниже 50,
  // поэтому граница ставится над строкой 3, а не над строкой 2.
  @Test
  void thickSeparatorIsDrawnAboveFirstRankBelowFiftyAcrossAllColumns() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(
        male("a", "Алексеев", "80"), male("x", "Хромов", "50"), male("b", "Беляев", "49.99"),
        male("c", "Громов", "20"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      for (int column = 0; column < HEADERS.size(); column++) {
        assertEquals(BorderStyle.THICK, sheet.getRow(3).getCell(column).getCellStyle().getBorderTop(),
            "Столбец " + column + " под разделителем");
        assertNotEquals(BorderStyle.THICK, topBorderOf(sheet.getRow(2), column),
            "Столбец " + column + " над разделителем не должен иметь жирной границы");
      }
    }
  }

  // Все ранги не ниже 50 — разделитель не нужен ни над одной строкой.
  @Test
  void noSeparatorWhenAllRanksAreNotBelowFifty() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST,
        List.of(male("a", "Алексеев", "80"), male("x", "Хромов", "50"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet sheet = workbook.getSheet("Мужчины");
      for (int column = 0; column < HEADERS.size(); column++) {
        assertNotEquals(BorderStyle.THICK, topBorderOf(sheet.getRow(2), column), "Столбец " + column);
      }
    }
  }

  // Пустая ячейка POI не создаёт: отсутствующая ячейка не имеет границы.
  private static BorderStyle topBorderOf(Row row, int column) {
    Cell cell = row.getCell(column);
    return cell == null ? BorderStyle.NONE : cell.getCellStyle().getBorderTop();
  }

  // Группа пишется кириллицей: М — мужчины, Ж — женщины; 21А — «21» и кириллическая «А» (как в таблице групп).
  // Мужчины: М21 (ранг 80) и М21А (ранг 60) в порядке ранга; женщина Ж18.
  @Test
  void groupIsWrittenWithCyrillicGenderLetter() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(
        male("a", "Алексеев", "80"),
        new RatingEntry("s", "Иван", "Хромов", 2005, "Лидер", AgeGenderGroup.M21A, new BigDecimal("60")),
        new RatingEntry("w", "Анна", "Смирнова", 2006, "Лидер", AgeGenderGroup.W18, new BigDecimal("70")))));

    try (XSSFWorkbook workbook = open(file)) {
      assertEquals(List.of("М21", "М21А"), columnValues(workbook.getSheet("Мужчины"), GROUP));
      assertEquals(List.of("Ж18"), columnValues(workbook.getSheet("Женщины"), GROUP));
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

  // Таблица на листе «Метаданные» без отдельного заголовка: первая строка — названия столбцов жирным, затем строки
  // данных; строка после последней строки таблицы пустая.
  @Test
  void metadataTableIsWrittenWithBoldColumnHeadersAndRows() throws IOException {
    RatingTable table = new RatingTable(List.of("Уровни соревнования", "Коэффициент"),
        List.of(List.of("Онежская весна", "1.05"), List.of("Клубный кубок Карелии", "1.20")));
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of()),
        eventDirectory(), null, protocolFile(), List.of(), List.of(), List.of(table));

    try (XSSFWorkbook workbook = open(generator.generateRatingFile(request))) {
      Sheet metadata = workbook.getSheet("Метаданные");
      int header = rowIndexOf(metadata, "Уровни соревнования");
      assertTrue(isBold(workbook, metadata.getRow(header).getCell(0)));
      assertEquals(List.of("Уровни соревнования", "Коэффициент"), rowValues(metadata.getRow(header)));
      assertEquals(List.of("Онежская весна", "1.05"), rowValues(metadata.getRow(header + 1)));
      assertEquals(List.of("Клубный кубок Карелии", "1.20"), rowValues(metadata.getRow(header + 2)));
      assertTrue(metadata.getRow(header + 3) == null || isBlank(metadata.getRow(header + 3), 0));
    }
  }

  // Порядок листа «Метаданные»: параметры; затем две пустые строки и таблицы, между таблицами одна пустая строка;
  // затем две пустые строки и проигнорированные результаты. Строки без ячеек в POI не создаются — getRow вернёт null.
  @Test
  void tablesFollowParametersAfterTwoBlankRowsAndIgnoredResultsFollowTablesAfterTwoBlankRows() throws IOException {
    RatingTable first = new RatingTable(List.of("Первая таблица", "Значение"), List.of(List.of("а", "1")));
    RatingTable second = new RatingTable(List.of("Вторая таблица", "Значение"), List.of(List.of("б", "2")));
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of()),
        eventDirectory(), null, protocolFile(), List.of("Проигнорированный участник"), List.of(),
        List.of(new RatingParameter("Тип старта", "раздельный"), first, second));

    try (XSSFWorkbook workbook = open(generator.generateRatingFile(request))) {
      Sheet metadata = workbook.getSheet("Метаданные");
      int parameter = rowIndexOf(metadata, "Тип старта");
      assertBlankRows(metadata, parameter + 1, parameter + 2);
      assertEquals(List.of("Первая таблица", "Значение"), rowValues(metadata.getRow(parameter + 3)));
      assertEquals(List.of("а", "1"), rowValues(metadata.getRow(parameter + 4)));
      assertBlankRows(metadata, parameter + 5, parameter + 5);
      assertEquals(List.of("Вторая таблица", "Значение"), rowValues(metadata.getRow(parameter + 6)));
      assertEquals(List.of("б", "2"), rowValues(metadata.getRow(parameter + 7)));
      assertBlankRows(metadata, parameter + 8, parameter + 9);
      assertEquals(List.of("Проигнорированный результат", "Проигнорированный участник"),
          rowValues(metadata.getRow(parameter + 10)));
    }
  }

  // Таблица t_сравнит на «Метаданные» по числу участников с результатом (application.yml: 2→2, 3→3, 5→4, 7→5):
  // строка на каждое число от 2 до 7; при 4 берётся 3 лучших, при 6 — 4 лучших, последняя строка подписана
  // «7 и более» (при 7 и больше — 5 лучших).
  @Test
  void competitionTablesFromDescriberListEveryParticipantCount() throws IOException {
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of()),
        eventDirectory(), null, protocolFile(), List.of(), List.of(),
        RatingParametersDescriber.describe(CompetitionLevel.PRIMARY_SPORT_SCHOOL, StartType.SEPARATE, 3));

    try (XSSFWorkbook workbook = open(generator.generateRatingFile(request))) {
      Sheet metadata = workbook.getSheet("Метаданные");
      int header = rowIndexOf(metadata, "Участников с результатом (без снятых)");
      assertEquals(List.of("Участников с результатом (без снятых)", "Лучших для t_сравнит"),
          rowValues(metadata.getRow(header)));
      assertEquals(List.of("2", "2"), rowValues(metadata.getRow(header + 1)));
      assertEquals(List.of("4", "3"), rowValues(metadata.getRow(header + 3)));
      assertEquals(List.of("7 и более", "5"), rowValues(metadata.getRow(header + 6)));
    }
  }

  // Заполненные столбцы листа «Метаданные» имеют ширину 8 см. При 96 пикселях на дюйм 8 см = 8 / 2,54 × 96 ≈ 302 пикселя;
  // допуск в 2 пикселя покрывает округление ширины, которую Excel хранит в символах.
  @Test
  void metadataColumnsAreEightCentimetersWide() throws IOException {
    Path file = generateFirstRating(RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))));

    try (XSSFWorkbook workbook = open(file)) {
      Sheet metadata = workbook.getSheet("Метаданные");
      for (int column = 0; column < 3; column++) {
        assertEquals(302, metadata.getColumnWidthInPixels(column), 2.0, "столбец " + column);
      }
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

  // Исправления пишутся на «Метаданные» через две пустые строки после проигнорированных результатов: одно исправление — одна строка.
  // Строки: проигнорированный результат, пустая, пустая, «Исправление» с описанием, «Исправление» с описанием.
  @Test
  void correctionsAreWrittenOneRowEachTwoBlankRowsAfterIgnoredResults() throws IOException {
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of()),
        eventDirectory(), null, protocolFile(), List.of("Проигнорированный участник"), List.of(),
        List.of(), Map.of(),
        List.of("группа М21; Иванов Иван; фамилия «Иванов» → «Петров»", "группа М21; Сидоров Сергей; место «2» → «3»"));

    try (XSSFWorkbook workbook = open(generator.generateRatingFile(request))) {
      Sheet metadata = workbook.getSheet("Метаданные");
      int ignored = rowIndexOf(metadata, "Проигнорированный результат");
      assertBlankRows(metadata, ignored + 1, ignored + 2);
      int first = rowIndexOf(metadata, "Исправление");
      assertEquals(ignored + 3, first);
      assertEquals(List.of("Исправление", "группа М21; Иванов Иван; фамилия «Иванов» → «Петров»"),
          rowValues(metadata.getRow(first)));
      assertEquals(List.of("Исправление", "группа М21; Сидоров Сергей; место «2» → «3»"),
          rowValues(metadata.getRow(first + 1)));
      assertTrue(metadata.getRow(first + 2) == null || isBlank(metadata.getRow(first + 2), 0));
    }
  }

  // Без проигнорированных результатов исправления идут после параметров тоже через две пустые строки.
  // Параметр «Тип старта» в строке p, пустые строки p+1 и p+2, первое исправление — в строке p+3.
  @Test
  void correctionsFollowParametersAfterTwoBlankRowsWhenNoIgnoredResults() throws IOException {
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of()),
        eventDirectory(), null, protocolFile(), List.of(), List.of(),
        List.of(new RatingParameter("Тип старта", "раздельный")), Map.of(),
        List.of("группа М21; Иванов Иван; команда «Лидер» → «пусто»"));

    try (XSSFWorkbook workbook = open(generator.generateRatingFile(request))) {
      Sheet metadata = workbook.getSheet("Метаданные");
      int parameter = rowIndexOf(metadata, "Тип старта");
      assertBlankRows(metadata, parameter + 1, parameter + 2);
      assertEquals(List.of("Исправление", "группа М21; Иванов Иван; команда «Лидер» → «пусто»"),
          rowValues(metadata.getRow(parameter + 3)));
    }
  }

  // Без исправлений на листе «Метаданные» нет строк «Исправление», даже если есть проигнорированные результаты.
  @Test
  void noCorrectionLabelWhenNoCorrectionsApplied() throws IOException {
    RatingFileRequest request = new RatingFileRequest(
        RatingSheets.of(RatingSeries.FOREST, List.of(male("a", "Алексеев", "80"))),
        RatingSheets.of(RatingSeries.FOREST, List.of()),
        eventDirectory(), null, protocolFile(), List.of("Проигнорированный участник"));

    try (XSSFWorkbook workbook = open(generator.generateRatingFile(request))) {
      assertFalse(hasLabel(workbook.getSheet("Метаданные"), "Исправление"));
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
      if (row != null && row.getCell(0) != null && row.getCell(0).getStringCellValue().equals(label)) {
        return index;
      }
    }
    throw new AssertionError("В метаданных нет строки «" + label + "»");
  }

  private static void assertBlankRows(Sheet metadata, int from, int to) {
    for (int index = from; index <= to; index++) {
      Row row = metadata.getRow(index);
      assertTrue(row == null || isBlank(row, 0), "строка " + (index + 1) + " должна быть пустой");
    }
  }

  private static List<String> columnValues(Sheet sheet, int column) {
    return java.util.stream.IntStream.rangeClosed(1, sheet.getLastRowNum())
        .mapToObj(index -> sheet.getRow(index).getCell(column).getStringCellValue())
        .toList();
  }

  private static boolean isBold(XSSFWorkbook workbook, Cell cell) {
    return workbook.getFontAt(cell.getCellStyle().getFontIndex()).getBold();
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
    if (row == null) {
      return true;
    }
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
