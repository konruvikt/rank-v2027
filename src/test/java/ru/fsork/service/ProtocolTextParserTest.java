package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;

class ProtocolTextParserTest {

  private static final String FILE_NAME = "test.pdf";
  private static final RatingSheets EMPTY_SHEET = RatingSheets.of(RatingSeries.FOREST, List.of());

  private final ProtocolTextParser parser = new ProtocolTextParser();

  // Заголовок «Ж10RR»: буква Ж задаёт женский пол, 10 — возраст, суффикс RR (раздельный/вид старта) на группу не влияет.
  // Строки: участник 1 и участник 12 — итого 2 участника в группе W10.
  @Test
  void groupHeaderWithSuffixIsMappedToFemaleAgeGroup() {
    String text = """
        Ж10RR
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40
        12 Макарова Ксения 2018 Istoc 830 н/с
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, EMPTY_SHEET);

    assertEquals(1, groups.size());
    assertEquals(AgeGroup.W10, groups.get(0).group());
    assertEquals(2, groups.get(0).participants().size());
    assertNull(groups.get(0).participants().get(0).participantId());
    assertEquals(ParticipantStatus.DID_NOT_START, groups.get(0).participants().get(1).status());
  }

  // Резервная строка «13 РЕРЕЗВ 733 н/с» — не участник соревнования, в состав группы не попадает.
  // В группе остаётся только участник 1 (Вангонен), строка резерва пропускается без ошибки.
  @Test
  void reserveRowIsSkipped() {
    String text = """
        Ж10RR
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40
        13 РЕРЕЗВ 733 н/с
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, EMPTY_SHEET);

    assertEquals(1, groups.get(0).participants().size());
    assertEquals("Вангонен", groups.get(0).participants().get(0).lastName());
  }

  // Буква М задаёт мужской пол: «М12RT» → M12, «Ж14» → W14. Порядок групп сохраняется как в протоколе.
  @Test
  void genderLetterDefinesMaleOrFemaleAgeGroupInProtocolOrder() {
    String text = """
        Ж14
        1 Коробейникова Алёна 2012 1р Istoc 510 00:34:15 1 40
        М12RT
        1 Гарамов Александр 2015 3р Лидер 715 00:16:47 1 40
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, EMPTY_SHEET);

    assertEquals(List.of(AgeGroup.W14, AgeGroup.M12), groups.stream().map(GroupResults::group).toList());
  }

  // Шапка страницы («дата, URL»), подвал «URL 1/9» и заголовок колонок между страницами игнорируются.
  // До разрыва страницы 2 участника, после — 1: итого 3 участника в группе M16.
  @Test
  void pageHeadersFootersAndColumnTitlesInsideGroupAreIgnored() {
    String text = """
        М16
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Военушкин Андрей 2011 1р Лидер 343 00:34:18 1 40
        2 Сергеев Александр 2010 1р Istoc 344 00:36:49 2 +2:31 37
        fso.karelia.ru/wp-content/uploads/2026/04/20260502_ResultList.html 1/9
        22.11.2026, 12:25 fso.karelia.ru/wp-content/uploads/2026/04/20260502_ResultList.html
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        3 Каменщиков Марк 2011 1р ППКУ 347 00:51:07 3 +16:49 35
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, EMPTY_SHEET);

    assertEquals(1, groups.size());
    assertEquals(3, groups.get(0).participants().size());
  }

  // Строки до первого заголовка группы (название, дата, отказ от ответственности) в результат не попадают.
  @Test
  void preambleBeforeFirstGroupIsIgnored() {
    String text = """
        Онежская весна 2026 - Кросс - классика (0830021811Я) -
        02.05.2026
        Данный протокол не является официальным документом
        Ж10RR
        1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, EMPTY_SHEET);

    assertEquals(1, groups.size());
    assertEquals(AgeGroup.W10, groups.get(0).group());
  }

  // Группа М20 в протоколе без строк участников: она сохраняется с пустым списком, а не теряется.
  @Test
  void emptyGroupIsKeptWithNoParticipants() {
    String text = """
        М20
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        М21
        1 Гришман Денис 1981 мс Лидер 117 00:35:35 1 40
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, EMPTY_SHEET);

    assertEquals(2, groups.size());
    assertEquals(AgeGroup.M20, groups.get(0).group());
    assertTrue(groups.get(0).participants().isEmpty());
    assertEquals(1, groups.get(1).participants().size());
  }

  // Открытый класс «О - КЛАСС» имеет другие колонки (баллы, штраф, итог) и в расчёте не участвует (README, 3.2).
  // Его строки и служебная строка копирайта пропускаются, даже если выглядят как участники.
  // Строка «1 Куокканен …» с «920 20 0 20 01:17:15» в обычном разборе дала бы ложный номер 20 — поэтому её игнорируем.
  @Test
  void openClassGroupAndItsRowsAreSkipped() {
    String text = """
        Ж14
        1 Коробейникова Алёна 2012 1р Istoc 510 00:34:15 1 40
        О - КЛАСС
        п/п Фамилия, Имя Г.р Разр. Команда Номер Баллы Штраф Итог Результат Место Очки
        1 Куокканен Екатерина 1974 1р Белые Ночи 920 20 0 20 01:17:15 1
        7 Колченкова Екатерина 1985 Стартовала 903 11 11 00:45:00 7
        SFR event centre. Copyright (C) Sportservice Ltd. 2007 - 2026
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, EMPTY_SHEET);

    assertEquals(1, groups.size());
    assertEquals(AgeGroup.W14, groups.get(0).group());
    assertEquals(1, groups.get(0).participants().size());
  }

  // Открытый класс в протоколе может называться латиницей «OPEN». Его строки пропускаются так же, как у «О - КЛАСС».
  // Строка «1 Петров Иван 2005 Лидер 101 00:20:00 1» под OPEN не попадает в результат, Ж14 остаётся с одним участником.
  @Test
  void latinOpenGroupAndItsRowsAreSkipped() {
    String text = """
        Ж14
        1 Коробейникова Алёна 2012 1р Istoc 510 00:34:15 1 40
        OPEN
        1 Петров Иван 2005 Лидер 101 00:20:00 1
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, EMPTY_SHEET);

    assertEquals(1, groups.size());
    assertEquals(AgeGroup.W14, groups.get(0).group());
    assertEquals(1, groups.get(0).participants().size());
  }

  // «Ж финал» и «М финал» учитываются как Ж21 и М21 (README, 3.2).
  @Test
  void finalGroupsAreMappedToTwentyOneAge() {
    String text = """
        Ж финал
        1 Лахманова Татьяна 1987 мс КУЗЬМОЛОВО 207 00:39:36 1 40
        М финал
        1 Гришман Денис 1981 мс Лидер 117 00:35:35 1 40
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, EMPTY_SHEET);

    assertEquals(List.of(AgeGroup.W21, AgeGroup.M21), groups.stream().map(GroupResults::group).toList());
  }

  // Строка «Непонятная строка» на 4-й строке текста не похожа ни на участника, ни на заголовок, ни на служебную.
  // Ошибка должна указать номер строки и её текст.
  @Test
  void unrecognizedLineInsideGroupIsReportedWithLineNumber() {
    String text = """
        Ж10RR
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40
        Непонятная строка
        """;

    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> parser.parse(FILE_NAME, text, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("строка 4"), exception.getMessage());
    assertTrue(exception.getMessage().contains("Непонятная строка"), exception.getMessage());
  }

  // Участник «1 Иванов Иван 2010 Лидер 835 00:15:30» указан как финишировавший, но без места (строка 2 текста).
  // Причина ошибки от доменного объекта должна попасть в сообщение вместе с номером строки.
  @Test
  void invalidParticipantDataIsReportedWithLineNumberAndReason() {
    String text = """
        Ж10RR
        1 Иванов Иван 2010 Лидер 835 00:15:30
        """;

    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> parser.parse(FILE_NAME, text, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("строка 2"), exception.getMessage());
    assertTrue(exception.getMessage().contains("место не указано"), exception.getMessage());
  }

  // Возрастная группа «Ж30» не существует в AgeGroup, поэтому ошибка указывает строку и название группы.
  @Test
  void unknownAgeGroupIsReportedWithLineNumber() {
    String text = """
        Ж30
        """;

    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> parser.parse(FILE_NAME, text, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("строка 1"), exception.getMessage());
    assertTrue(exception.getMessage().contains("Ж30"), exception.getMessage());
  }

  // Текст без единой группы означает, что протокол не распознан. Об этом сообщаем явно.
  @Test
  void textWithoutAnyGroupIsRejected() {
    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> parser.parse(FILE_NAME, "Онежская весна 2026\n02.05.2026\n", EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("не найдено ни одной возрастной группы"), exception.getMessage());
  }

  // Пол берётся из заголовка группы «М18» (мужчина). Участник «Иванов Иван 2010» есть в листе как «Иванов Иван 2010, M16»:
  // поиск на первом этапе (пол, фамилия, имя, год) находит его, и в результат попадает id «m-a».
  @Test
  void participantIdIsMappedFromRatingSheetUsingGroupGender() {
    String text = """
        М18
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Иванов Иван 2010 Лидер 835 00:15:30 1 40
        """;
    RatingSheets sheet = RatingSheets.of(RatingSeries.FOREST, List.of(
        new RatingEntry("m-a", "Иван", "Иванов", 2010, "Лидер", AgeGroup.M16, new BigDecimal("100"))));

    List<GroupResults> groups = parser.parse(FILE_NAME, text, sheet);

    assertEquals("m-a", groups.get(0).participants().get(0).participantId());
  }}
