package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;

class ProtocolTextParserTest {

  private static final String FILE_NAME = "test.pdf";
  private static final int COMPETITION_YEAR = 2026;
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

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(1, groups.size());
    assertEquals(AgeGenderGroup.W10, groups.get(0).group());
    assertEquals(2, groups.get(0).participants().size());
    assertNull(groups.get(0).participants().get(0).participantId());
    assertEquals(ParticipantStatus.DID_NOT_START, groups.get(0).participants().get(1).status());
  }

  // Результат дольше трёх часов игнорируется: «Медленный» с 03:00:01 (на 1 с больше границы) пропускается,
  // «Быстрый» с 00:15:30 остаётся. Итого в группе М18 один участник.
  @Test
  void resultOverThreeHoursIsIgnored() {
    String text = """
        М18
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Медленный Пётр 2010 Лидер 835 03:00:01 1 40
        2 Быстрый Иван 2010 Лидер 836 00:15:30 2 39
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(1, groups.get(0).participants().size());
    assertEquals("Быстрый", groups.get(0).participants().get(0).lastName());
  }

  // Год рождения не соответствует группе: М10 в 2026 — 2026 − 10 = 2016, с допуском 2015.
  // Участник 2014 г.р. (на два года старше границы) игнорируется; участники 2015 г.р. (допуск на один год) и 2016 г.р. остаются.
  @Test
  void participantWithBirthYearOutsideGroupIsIgnored() {
    String text = """
        М10
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Старшый Олег 2014 Лидер 101 00:20:00 1 40
        2 Средний Петя 2015 Лидер 103 00:20:30 2 39
        3 Младший Коля 2016 Лидер 102 00:21:00 3 38
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(2, groups.get(0).participants().size());
    assertEquals("Средний", groups.get(0).participants().get(0).lastName());
    assertEquals("Младший", groups.get(0).participants().get(1).lastName());
  }

  // Игнорируемые результаты попадают в список сообщений для листа «Метаданные»: участник 2014 г.р. в М10 (возраст)
  // и «Медленный» 03:00:01 (время, на 1 с больше границы). Итого два сообщения, каждое — о своём основании.
  @Test
  void ignoredResultsAreReturnedWithAgeAndTimeMessages() {
    String text = """
        М10
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Старшый Олег 2014 Лидер 101 00:20:00 1 40
        2 Медленный Пётр 2016 Лидер 102 03:00:01 2 39
        3 Младший Коля 2016 Лидер 103 00:21:00 3 38
        """;

    List<String> ignored = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).ignoredResults();

    assertEquals(2, ignored.size(), ignored.toString());
    assertTrue(ignored.stream().anyMatch(message -> message.contains("2015 год рождения и младше")), ignored.toString());
    assertTrue(ignored.stream().anyMatch(message -> message.contains("больше трёх часов")), ignored.toString());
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

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(1, groups.get(0).participants().size());
    assertEquals("Вангонен", groups.get(0).participants().get(0).lastName());
  }

  // Буква М задаёт мужской пол: «М12RT» → M12, «Ж14» → W14. Порядок групп сохраняется как в протоколе.
  @Test
  void genderLetterDefinesMaleOrFemaleAgeGroupInProtocolOrder() {
    String text = """
        Ж14
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Коробейникова Алёна 2012 1р Istoc 510 00:34:15 1 40
        М12RT
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Гарамов Александр 2015 3р Лидер 715 00:16:47 1 40
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(List.of(AgeGenderGroup.W14, AgeGenderGroup.M12), groups.stream().map(GroupResults::group).toList());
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

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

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
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        Ж10RR
        1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(1, groups.size());
    assertEquals(AgeGenderGroup.W10, groups.get(0).group());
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

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(2, groups.size());
    assertEquals(AgeGenderGroup.M20, groups.get(0).group());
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

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(1, groups.size());
    assertEquals(AgeGenderGroup.W14, groups.get(0).group());
    assertEquals(1, groups.get(0).participants().size());
  }

  // Заголовок открытого класса в протоколе может содержать номер после названия: «О - КЛАСС 1».
  // Он распознаётся как открытый класс, его строки не попадают в результат, Ж14 остаётся с одним участником.
  @Test
  void openClassHeaderWithTrailingNumberIsSkipped() {
    String text = """
        Ж14
        1 Коробейникова Алёна 2012 1р Istoc 510 00:34:15 1 40
        О - КЛАСС 1
        п/п Фамилия, Имя Г.р Разр. Команда Номер Баллы Штраф Итог Результат Место Очки
        1 Куокканен Екатерина 1974 1р Белые Ночи 920 20 0 20 01:17:15 1
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(1, groups.size());
    assertEquals(1, groups.get(0).participants().size());
  }

  // Открытый класс в протоколе может называться латиницей «OPEN». Его строки пропускаются так же, как у «О - КЛАСС».
  // Строка «1 Петров Иван 2005 Лидер 101 00:20:00 1» под OPEN не попадает в результат, Ж14 остаётся с одним участником.
  @Test
  void latinOpenGroupAndItsRowsAreSkipped() {
    String text = """
        Ж14
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Коробейникова Алёна 2012 1р Istoc 510 00:34:15 1 40
        OPEN
        1 Петров Иван 2005 Лидер 101 00:20:00 1
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(1, groups.size());
    assertEquals(AgeGenderGroup.W14, groups.get(0).group());
    assertEquals(1, groups.get(0).participants().size());
  }

  // «Ж финал» и «М финал» учитываются как Ж21 и М21 (README, 3.2).
  @Test
  void finalGroupsAreMappedToTwentyOneAge() {
    String text = """
        Ж финал
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Лахманова Татьяна 1987 мс КУЗЬМОЛОВО 207 00:39:36 1 40
        М финал
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Гришман Денис 1981 мс Лидер 117 00:35:35 1 40
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(List.of(AgeGenderGroup.W21, AgeGenderGroup.M21), groups.stream().map(GroupResults::group).toList());
  }

  // «Ж21А» — особая группа (README, 4.1), а не открытый класс: она попадает в результат как группа W21A,
  // её участники сохраняются. Год рождения 1987 допустим, так как у группы с возрастом 21 ограничения по году нет.
  @Test
  void specialWomenTwentyOneAGroupIsKeptAsSeparateGroup() {
    String text = """
        Ж21А
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Лахманова Татьяна 1987 мс КУЗЬМОЛОВО 207 00:39:36 1 40
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(List.of(AgeGenderGroup.W21A), groups.stream().map(GroupResults::group).toList());
    assertEquals(1, groups.get(0).participants().size());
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
        () -> parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("строка 4"), exception.getMessage());
    assertTrue(exception.getMessage().contains("Непонятная строка"), exception.getMessage());
  }

  // Участник «1 Иванов Иван 2010 Лидер 835 00:15:30» указан как финишировавший, но без места (строка 3 текста:
  // строка 1 — заголовок группы, строка 2 — заголовок таблицы).
  // Причина ошибки от доменного объекта должна попасть в сообщение вместе с номером строки.
  @Test
  void invalidParticipantDataIsReportedWithLineNumberAndReason() {
    String text = """
        Ж10RR
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Иванов Иван 2010 Лидер 835 00:15:30
        """;

    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("строка 3"), exception.getMessage());
    assertTrue(exception.getMessage().contains("место не указано"), exception.getMessage());
  }

  // Возрастная группа «Ж30» не существует в AgeGenderGroup, поэтому ошибка указывает строку и название группы.
  @Test
  void unknownAgeGroupIsReportedWithLineNumber() {
    String text = """
        Ж30
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        """;

    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("строка 1"), exception.getMessage());
    assertTrue(exception.getMessage().contains("Ж30"), exception.getMessage());
  }

  // Текст без заголовка таблицы не похож ни на один известный формат: формат не определён, и это сообщаем явно.
  @Test
  void textWithoutKnownTableHeaderIsRejectedAsUnknownFormat() {
    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> parser.parse(FILE_NAME, "Онежская весна 2026\n02.05.2026\n", COMPETITION_YEAR, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("Не удалось определить формат протокола"), exception.getMessage());
  }

  // Заголовок таблицы есть, а групп нет: протокол распознан, но пуст — сообщаем об отсутствии групп.
  @Test
  void headerWithoutAnyGroupIsRejected() {
    String text = """
        Онежская весна 2026
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        """;

    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("не найдено ни одной возрастной группы"), exception.getMessage());
  }

  // Протокол нового формата (дата рождения вместо года): группы «ДЕВОЧКИ (до 11 лет)» → W10, «ЖЕНЩИНЫ» → W21.
  // Шапка страницы между группами («Золотая осень», «ПРОТОКОЛ РЕЗУЛЬТАТОВ», «Главный судья», номер страницы) пропускается.
  // Открытый класс «OPEN 26 кп» со строками, где есть колонки баллов, в результат не попадает.
  // Итого: W10 — 2 участника («1 Иванова» финишировала, «2 Ежкова» — н/с), W21 — 1 участник.
  // Год рождения «30.03.2017» даёт 2017 у Ивановой.
  @Test
  void birthDateProtocolIsParsedWithPageHeadersAndOpenClassSkipped() {
    String text = """
        Управление физической культуры, спорта и молодежной политики
        Золотая осень - 2025
        ПРОТОКОЛ РЕЗУЛЬТАТОВ
        Кросс - классика - общий старт (0830031811Я) Сулажгора, 27.09.2026
        OPEN 26 кп
        п/п Фамилия, Имя, Отчество Дата рожд. Разр. Команда Номер Баллы Штраф Итог Результат Место
        1 Тойвонен Евгений Александрович 06.08.2018 3ю Лидер 266 8 8 00:46:42 1
        SFR event centre Copyright(C) Sportservice Ltd.          www.sportsystem.ru
        1
        Главный судья _______________ Михалко И.А. (СС1К) Главный секретарь _______________ Петухов А.Л. (СС1К)
        Управление физической культуры, спорта и молодежной политики
        Золотая осень - 2025
        ПРОТОКОЛ РЕЗУЛЬТАТОВ
        ДЕВОЧКИ (до 11 лет) 8 кп 1,400 км
        п/п Фамилия, Имя, Отчество Дата рожд. Разр. Команда Номер Результат Место
        1 Иванова Василиса Алексеевна 30.03.2017 1ю Лидер 578 00:19:08 1
        2 Ежкова Олеся Германовна 02.04.2016 3ю Лидер 711 н/с
        Квалификационный уровень соревнований: 2
        2ю - 108% - 00:09:06    3р - 121% - 00:30:56
        ЖЕНЩИНЫ 16 кп 4,600 км
        п/п Фамилия, Имя, Отчество Дата рожд. Разр. Команда Номер Результат Место
        1 Лахманова Татьяна Ивановна 1987 мс КУЗЬМОЛОВО 207 00:39:36 1
        """;

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).groups();

    assertEquals(List.of(AgeGenderGroup.W10, AgeGenderGroup.W21), groups.stream().map(GroupResults::group).toList());
    assertEquals(2, groups.get(0).participants().size());
    assertEquals(1, groups.get(1).participants().size());
    assertEquals(2017, groups.get(0).participants().get(0).birthYear());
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
        new RatingEntry("m-a", "Иван", "Иванов", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("100"))));

    List<GroupResults> groups = parser.parse(FILE_NAME, text, COMPETITION_YEAR, sheet).groups();

    assertEquals("m-a", groups.get(0).participants().get(0).participantId());
  }

  // Исправление №1 меняет фамилию «Иванов» на «Петров» до сопоставления с листом ранга.
  // В листе ранга есть Петров Иван 2010 г.р. из команды «Лидер» с id «m-p», поэтому id присваивается именно ему.
  // Без исправления сопоставления с id не было бы: в листе нет Иванова с таким id.
  @Test
  void correctionIsAppliedBeforeParticipantIdMapping() {
    String text = """
        М18
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Иванов Иван 2010 Лидер 835 00:15:30 1 40
        """;
    RatingSheets sheet = RatingSheets.of(RatingSeries.FOREST, List.of(
        new RatingEntry("m-p", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("100"))));
    List<ParticipantCorrection> corrections = List.of(correction(1, AgeGenderGroup.M18,
        Map.of(CorrectionField.LAST_NAME, "Иванов", CorrectionField.FIRST_NAME, "Иван", CorrectionField.BIRTH_YEAR, "2010"),
        Map.of(CorrectionField.LAST_NAME, "Петров")));

    ProtocolTextParser.ParseResult result = parser.parse(FILE_NAME, text, COMPETITION_YEAR, sheet, corrections);

    assertEquals("Петров", result.groups().get(0).participants().get(0).lastName());
    assertEquals("m-p", result.groups().get(0).participants().get(0).participantId());
    assertEquals(1, result.appliedCorrections().size());
  }

  // Участник «Старшый Олег 2014» из М10 без исправления игнорируется: 2014 г.р. вне допуска группы (см. тест выше).
  // Исправление №1 меняет год рождения на 2016 (2026 − 10 = 2016, допуск проходит). После исправления участник остаётся,
  // и список проигнорированных результатов пуст: проверка года выполняется уже по исправленным данным.
  @Test
  void correctedBirthYearMakesParticipantValid() {
    String text = """
        М10
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Старшый Олег 2014 Лидер 101 00:20:00 1 40
        """;
    List<ParticipantCorrection> corrections = List.of(correction(1, AgeGenderGroup.M10,
        Map.of(CorrectionField.LAST_NAME, "Старшый", CorrectionField.FIRST_NAME, "Олег", CorrectionField.BIRTH_YEAR, "2014"),
        Map.of(CorrectionField.BIRTH_YEAR, "2016")));

    ProtocolTextParser.ParseResult result = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET, corrections);

    assertEquals(1, result.groups().get(0).participants().size());
    assertEquals(2016, result.groups().get(0).participants().get(0).birthYear());
    assertTrue(result.ignoredResults().isEmpty(), result.ignoredResults().toString());
  }

  // «Медленный Пётр» с результатом 03:00:01 (на 1 с больше границы) без исправления пропускается.
  // Исправление №1 записывает результат 02:59:59 = 2 ч 59 мин 59 с = 10 799 с: это меньше трёх часов, участник остаётся.
  @Test
  void correctedResultUnderThreeHoursIsKept() {
    String text = """
        М18
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Медленный Пётр 2010 Лидер 835 03:00:01 1 40
        """;
    List<ParticipantCorrection> corrections = List.of(correction(1, AgeGenderGroup.M18,
        Map.of(CorrectionField.LAST_NAME, "Медленный", CorrectionField.FIRST_NAME, "Пётр", CorrectionField.RESULT, "03:00:01"),
        Map.of(CorrectionField.RESULT, "02:59:59")));

    ProtocolTextParser.ParseResult result = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET, corrections);

    assertEquals(1, result.groups().get(0).participants().size());
    assertEquals(Duration.ofSeconds(10_799), result.groups().get(0).participants().get(0).time());
    assertTrue(result.ignoredResults().isEmpty(), result.ignoredResults().toString());
  }

  // Corner case: исправление меняет год рождения на «2010» (2026 − 10 = 2016, допуск 2015). Такой год для М10 — ошибка,
  // участник снова игнорируется при проверке возраста уже после исправления, и попадает в список проигнорированных.
  @Test
  void correctedBirthYearOutsideGroupIsIgnoredAfterCorrection() {
    String text = """
        М10
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Старшый Олег 2016 Лидер 101 00:20:00 1 40
        """;
    List<ParticipantCorrection> corrections = List.of(correction(1, AgeGenderGroup.M10,
        Map.of(CorrectionField.LAST_NAME, "Старшый", CorrectionField.FIRST_NAME, "Олег", CorrectionField.BIRTH_YEAR, "2016"),
        Map.of(CorrectionField.BIRTH_YEAR, "2010")));

    ProtocolTextParser.ParseResult result = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET, corrections);

    assertTrue(result.groups().get(0).participants().isEmpty());
    assertEquals(1, result.ignoredResults().size(), result.ignoredResults().toString());
  }

  // В протоколе нет участника «Кузнецов» в группе М18: исправление не применяется, ошибка содержит его номер.
  @Test
  void correctionWithoutParticipantInProtocolIsRejected() {
    String text = """
        М18
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Иванов Иван 2010 Лидер 835 00:15:30 1 40
        """;
    List<ParticipantCorrection> corrections = List.of(correction(1, AgeGenderGroup.M18,
        Map.of(CorrectionField.LAST_NAME, "Кузнецов", CorrectionField.FIRST_NAME, "Иван", CorrectionField.BIRTH_YEAR, "2010"),
        Map.of(CorrectionField.TEAM, "Спартак")));

    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET, corrections));

    assertTrue(exception.getMessage().contains("Исправление №1"), exception.getMessage());
    assertTrue(exception.getMessage().contains("нет участника"), exception.getMessage());
  }

  // Corner case: исправления не достают до открытого класса — его строки в группы не входят.
  // Петров из «OPEN» не найден в группе Ж14, поэтому исправление отклоняется.
  @Test
  void correctionDoesNotReachOpenClassParticipants() {
    String text = """
        Ж14
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Коробейникова Алёна 2012 1р Istoc 510 00:34:15 1 40
        OPEN
        1 Петров Иван 2005 Лидер 101 00:20:00 1
        """;
    List<ParticipantCorrection> corrections = List.of(correction(1, AgeGenderGroup.W14,
        Map.of(CorrectionField.LAST_NAME, "Петров", CorrectionField.FIRST_NAME, "Иван", CorrectionField.BIRTH_YEAR, "2005"),
        Map.of(CorrectionField.TEAM, "Спартак")));

    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET, corrections));

    assertTrue(exception.getMessage().contains("нет участника"), exception.getMessage());
  }

  // Два исправления попадают в результат в порядке файла: №1 меняет команду Иванова, №2 — место Сидорова с 2 на 3.
  // Описания в списке в том же порядке, а группа указана как «М18».
  @Test
  void appliedCorrectionsAreReturnedInFileOrder() {
    String text = """
        М18
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Иванов Иван 2010 Лидер 835 00:15:30 1 40
        2 Сидоров Сергей 2010 Лидер 836 00:16:00 2 39
        """;
    List<ParticipantCorrection> corrections = List.of(
        correction(1, AgeGenderGroup.M18, Map.of(CorrectionField.LAST_NAME, "Иванов", CorrectionField.FIRST_NAME, "Иван",
                CorrectionField.BIRTH_YEAR, "2010"),
            Map.of(CorrectionField.TEAM, "Спартак")),
        correction(2, AgeGenderGroup.M18, Map.of(CorrectionField.LAST_NAME, "Сидоров", CorrectionField.FIRST_NAME, "Сергей",
                CorrectionField.BIRTH_YEAR, "2010"),
            Map.of(CorrectionField.PLACE, "3")));

    ProtocolTextParser.ParseResult result = parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET, corrections);

    assertEquals(List.of(
        "группа М18; Иванов Иван; команда «Лидер» → «Спартак»",
        "группа М18; Сидоров Сергей; место «2» → «3»"), result.appliedCorrections());
  }

  // Без исправлений (перегрузка без списка) список примененных исправлений пуст.
  @Test
  void parseWithoutCorrectionsHasNoAppliedCorrections() {
    String text = """
        М18
        п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
        1 Иванов Иван 2010 Лидер 835 00:15:30 1 40
        """;

    assertTrue(parser.parse(FILE_NAME, text, COMPETITION_YEAR, EMPTY_SHEET).appliedCorrections().isEmpty());
  }

  private static ParticipantCorrection correction(int number, AgeGenderGroup group,
      Map<CorrectionField, String> oldValues, Map<CorrectionField, String> newValues) {
    return new ParticipantCorrection(number, group, oldValues, newValues);
  }
}
