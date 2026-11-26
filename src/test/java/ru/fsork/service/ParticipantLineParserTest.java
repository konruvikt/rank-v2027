package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;

class ParticipantLineParserTest {

  private final ParticipantLineParser parser = new ParticipantLineParser();

  // Разряд 1ю из колонки «Разр.» сохраняется как разряд и не попадает в команду; команда — «Лидер».
  @Test
  void sportRankIsParsedSeparatelyFromTeam() {
    ParticipantResult result = parse("1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40");

    assertEquals(ru.fsork.dto.SportRank.FIRST_YOUTH, result.sportRank());
    assertEquals("Лидер", result.team());
  }

  // Разряд «1» (не юношеский) распознаётся так же, как и «1ю»: 1 Иванов Иван 2000 1 Лидер → разряд 1, команда «Лидер».
  // Разряд мсмк в нижнем регистре также находит МСМК.
  @Test
  void numericAndTitleSportRanksAreParsed() {
    ParticipantResult numeric = parse("1 Иванов Иван 2000 1 Лидер 835 00:15:30 1 40");
    ParticipantResult title = parse("2 Петров Пётр 1990 мсмк Лидер 835 00:16:30 2 +1:00 30");

    assertEquals(ru.fsork.dto.SportRank.FIRST, numeric.sportRank());
    assertEquals("Лидер", numeric.team());
    assertEquals(ru.fsork.dto.SportRank.MSMK, title.sportRank());
    assertEquals("Лидер", title.team());
  }

  // Строки из протоколов: «3р» у Павловой (2014, команда «Лидер»), «1р» у Хайрулловой (2013, команда «Istoc»),
  // «2ю» у Ежковой (2016, команда «Лидер»). Все разряды распознаются, команда не захватывает разряд.
  @Test
  void rSuffixAndYouthRanksFromRealProtocolLinesAreParsed() {
    ParticipantResult regular = parse("2 Павлова Екатерина 2014 3р Лидер 184 00:21:25 2 +2:36");
    ParticipantResult firstRegular = parse("1 Хайруллова Дарина 2013 1р Istoc 139 00:29:11 1");
    ParticipantResult secondYouth = parse("7 Ежкова Олеся 2016 2ю Лидер 165 00:31:20 7 +12:31");

    assertEquals(ru.fsork.dto.SportRank.THIRD, regular.sportRank());
    assertEquals("Лидер", regular.team());
    assertEquals(ru.fsork.dto.SportRank.FIRST, firstRegular.sportRank());
    assertEquals("Istoc", firstRegular.team());
    assertEquals(ru.fsork.dto.SportRank.SECOND_YOUTH, secondYouth.sportRank());
    assertEquals("Лидер", secondYouth.team());
  }

  // Время 00:17:36 = 17 × 60 + 36 = 1056 с. Место 2. Отставание «+2:06» и очки 37 в результат не входят.
  @Test
  void finishedParticipantWithGapIsParsedWithTimeAndPlace() {
    ParticipantResult result = parse("2 Иванова Василиса 2017 3ю Лидер 842 00:17:36 2 +2:06 37");

    assertNull(result.participantId());
    assertEquals("Иванова", result.lastName());
    assertEquals("Василиса", result.firstName());
    assertEquals(ParticipantStatus.FINISHED, result.status());
    assertEquals(2, result.place());
    assertEquals(Duration.ofSeconds(1056), result.time());
  }

  // Время 00:15:30 = 15 × 60 + 30 = 930 с. Отставания у победителя нет, поэтому после места сразу идут очки 40.
  @Test
  void winnerWithoutGapIsParsed() {
    ParticipantResult result = parse("1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40");

    assertEquals("Вангонен", result.lastName());
    assertEquals("Полина", result.firstName());
    assertEquals(1, result.place());
    assertEquals(Duration.ofSeconds(930), result.time());
  }

  // Время 01:19:53 = 1 × 3600 + 19 × 60 + 53 = 4793 с. Часы в формате hh:mm:ss должны учитываться.
  @Test
  void timeWithHoursIsParsed() {
    ParticipantResult result = parse("6 Соболева Наталья 2014 3ю Кандалакша СШ 742 01:19:53 6 +62:04 31");

    assertEquals(Duration.ofSeconds(4793), result.time());
  }

  // Команда «РСШОР Кекин И. А» содержит точку и пробелы, но номер 508 всё равно находится перед «н/с».
  @Test
  void didNotStartParticipantHasNoPlaceAndNoTime() {
    ParticipantResult result = parse("12 Макарова Дана 2013 2ю РСШОР Кекин И. А 508 н/с");

    assertNull(result.participantId());
    assertEquals(ParticipantStatus.DID_NOT_START, result.status());
    assertNull(result.place());
    assertNull(result.time());
  }

  // В протоколе «снят» часто набирается латинской «c». Оба варианта написания означают DNF.
  @Test
  void withdrawnParticipantIsDnfForLatinAndCyrillicSpelling() {
    ParticipantResult latin = parse("9 Сорока Таисия 2011 Лидер 734 cнят");
    ParticipantResult cyrillic = parse("9 Сорока Таисия 2011 Лидер 734 снят");

    assertEquals(ParticipantStatus.DNF, latin.status());
    assertEquals(ParticipantStatus.DNF, cyrillic.status());
    assertNull(latin.place());
    assertNull(latin.time());
  }

  // В строке «РЕРЕЗВ 733 н/с» указана только фамилия (резервный участник без имени). Имя остаётся пустым.
  @Test
  void participantWithoutFirstNameIsParsedWithEmptyFirstName() {
    ParticipantResult result = parse("13 РЕРЕЗВ 733 н/с");

    assertEquals("РЕРЕЗВ", result.lastName());
    assertEquals("", result.firstName());
    assertNull(result.participantId());
  }

  // В строке «21986» вместо года 2019 опечатка: это не год, поэтому год рождения не распознан (null).
  // Имя, место и номер извлекаются верно, а «Петрозаводск лично» не склеивается с опечаткой: команда — «Петрозаводск лично».
  // Время 00:39:54 = 39 × 60 + 54 = 2394 с.
  @Test
  void brokenBirthYearDoesNotBreakParsing() {
    ParticipantResult result = parse("7 Рекалов Кириилл 21986 Петрозаводск лично 214 00:39:54 7 +2:37 30");

    assertEquals("Рекалов", result.lastName());
    assertEquals("Кириилл", result.firstName());
    assertNull(result.participantId());
    assertNull(result.birthYear());
    assertEquals("Петрозаводск лично", result.team());
    assertEquals(7, result.place());
    assertEquals(Duration.ofSeconds(2394), result.time());
  }

  // Год рождения «2016» и команда «Лидер» из строки «1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40».
  // Разряд «1ю» в команду не входит. Номер «835» из протокола в результат не попадает.
  @Test
  void birthYearAndTeamAreParsedWithoutRankAndParticipantNumber() {
    ParticipantResult result = parse("1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40");

    assertEquals(2016, result.birthYear());
    assertEquals("Лидер", result.team());
    assertEquals("Вангонен", result.lastName());
    assertNull(result.participantId());
  }

  // Команда «Балтийский берег - Витязь» содержит пробелы и дефис и разбирается целиком до номера участника 728.
  // Разряд «1ю» пропускается. Отставание «+17:38» и очки 32 в команду не входят.
  @Test
  void teamWithSpacesAndDashIsParsedWhole() {
    ParticipantResult result = parse("5 Жукова Виктория 2015 1ю Балтийский берег - Витязь 728 00:35:27 5 +17:38 32");

    assertEquals("Балтийский берег - Витязь", result.team());
    assertEquals(ParticipantStatus.FINISHED, result.status());
  }

  // Строка без разряда: «Петрозаводск, лично» — команда с запятой. Участник не стартовал, поэтому места и времени нет.
  @Test
  void teamWithoutRankIsParsed() {
    ParticipantResult result = parse("13 Михновская Ульяна 2018 Петрозаводск, лично 834 н/с");

    assertEquals(2018, result.birthYear());
    assertEquals("Петрозаводск, лично", result.team());
    assertEquals(ParticipantStatus.DID_NOT_START, result.status());
  }

  // Разряд «кмс» (кандидат в мастера) пропускается. Цифра 2 в названии «СШОР-2» принадлежит команде, а не разряду.
  // Время 01:02:37 = 3600 + 2 × 60 + 37 = 3757 с.
  @Test
  void rankKmsIsSkippedAndDigitsInTeamNameAreKept() {
    ParticipantResult result = parse("1 Максименко Олеся 2007 кмс СШОР-2 СЕВЕРНЫЙ ВЕТЕР 212 01:02:37 1 40");

    assertEquals(2007, result.birthYear());
    assertEquals("СШОР-2 СЕВЕРНЫЙ ВЕТЕР", result.team());
    assertEquals(Duration.ofSeconds(3757), result.time());
  }

  // В строке «1 Иванов Иван 2010 835 00:15:30 1 40» команды нет: между годом и номером 835 ничего не стоит.
  // Команда остаётся пустой строкой, год 2010 распознаётся.
  @Test
  void missingTeamGivesEmptyTeam() {
    ParticipantResult result = parse("1 Иванов Иван 2010 835 00:15:30 1 40");

    assertEquals(2010, result.birthYear());
    assertEquals("", result.team());
  }

  // Финишировавший участник без места не может попасть в ранг. Доменный объект выбрасывает понятную ошибку.
  @Test
  void finishedParticipantWithoutPlaceIsRejectedWithRussianMessage() {
    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> parser.parse("1 Иванов Иван 2010 Лидер 835 00:15:30"));

    assertTrue(exception.getMessage().contains("место не указано"), exception.getMessage());
  }

  // Время «00:75:00» — не время, а ошибка в протоколе. Строка не распознаётся как участник.
  @Test
  void lineWithInvalidTimeIsNotParticipant() {
    assertTrue(parser.parse("1 Иванов Иван 2010 Лидер 835 00:75:00 1 40").isEmpty());
  }

  // Заголовки групп, заголовки колонок, шапка и подвал страницы не являются строками участников.
  @Test
  void nonParticipantLinesAreRecognizedAsEmpty() {
    assertTrue(parser.parse("Ж10RR").isEmpty());
    assertTrue(parser.parse("п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки").isEmpty());
    assertTrue(parser.parse("fso.karelia.ru/wp-content/uploads/2026/04/20260502_ResultList.html 1/9").isEmpty());
    assertTrue(parser.parse("02.05.2026").isEmpty());
  }

  private ParticipantResult parse(String line) {
    Optional<ParticipantResult> result = parser.parse(line);
    assertTrue(result.isPresent(), "Строка должна распознаваться как участник: " + line);
    return result.get();
  }
}
