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
import ru.fsork.service.ParticipantLineParser.ParsedParticipant;

class ParticipantLineParserTest {

  private final ParticipantLineParser parser = new ParticipantLineParser();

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

  // В строке «21986» вместо года 2019 опечатка: это не год, поэтому имя, место и номер извлекаются верно.
  // Время 00:39:54 = 39 × 60 + 54 = 2394 с.
  @Test
  void brokenBirthYearDoesNotBreakParsing() {
    ParticipantResult result = parse("7 Рекалов Кириилл 21986 Петрозаводск лично 214 00:39:54 7 +2:37 30");

    assertEquals("Рекалов", result.lastName());
    assertEquals("Кириилл", result.firstName());
    assertNull(result.participantId());
    assertEquals(7, result.place());
    assertEquals(Duration.ofSeconds(2394), result.time());
  }

  // Год рождения «2016» из строки «1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40» сохраняется отдельно,
  // он нужен для сопоставления с рейтингом. Номер «835» из протокола в результат не попадает.
  @Test
  void birthYearIsReturnedSeparatelyFromResult() {
    ParsedParticipant parsed = parseParticipant("1 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40");

    assertEquals(2016, parsed.birthYear());
    assertEquals("Вангонен", parsed.result().lastName());
    assertNull(parsed.result().participantId());
  }

  // Финишировавший участник без места не может попасть в рейтинг. Доменный объект выбрасывает понятную ошибку.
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
    return parseParticipant(line).result();
  }

  private ParsedParticipant parseParticipant(String line) {
    Optional<ParsedParticipant> result = parser.parse(line);
    assertTrue(result.isPresent(), "Строка должна распознаваться как участник: " + line);
    return result.get();
  }
}
