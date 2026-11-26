package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;

class BirthDateProtocolFormatTest {

  private final BirthDateProtocolFormat format = new BirthDateProtocolFormat();

  // Группа «ДЕВОЧКИ (до 11 лет)»: граница «до N лет» означает возраст N − 1 (11 − 1 = 10), то есть W10.
  // «ЮНИОРКИ (до 21 года)»: 21 − 1 = 20, то есть W20. «МАЛЬЧИКИ» и «ЮНОШИ» дают мужские группы M10 и M14.
  @Test
  void juniorGroupTitlesMapToOneYearLessThanLimit() {
    assertGroup("ДЕВОЧКИ (до 11 лет) 8 кп 1,400 км", AgeGenderGroup.W10);
    assertGroup("ДЕВОЧКИ (до 13 лет) 9 кп 1,600 км", AgeGenderGroup.W12);
    assertGroup("ДЕВУШКИ (до 15 лет) 12 кп 2,800 км", AgeGenderGroup.W14);
    assertGroup("МАЛЬЧИКИ (до 11 лет) 8 кп 1,400 км", AgeGenderGroup.M10);
    assertGroup("ЮНОШИ (до 15 лет) 15 кп 4,0 км", AgeGenderGroup.M14);
    assertGroup("ЮНИОРКИ (до 21 года) 16 кп 4,600 км", AgeGenderGroup.W20);
  }

  // «ЖЕНЩИНЫ» и «МУЖЧИНЫ» без границы возраста — взрослые группы Ж21 и М21 (как «финал» в старом формате).
  // «Ж35» и «М45» задают возраст прямо: 35 → W35, 45 → M45.
  @Test
  void adultAndVeteranGroupsAreMapped() {
    assertGroup("ЖЕНЩИНЫ 16 кп 4,600 км", AgeGenderGroup.W21);
    assertGroup("МУЖЧИНЫ 18 кп 5,000 км", AgeGenderGroup.M21);
    assertGroup("Ж35 16 кп 4,600 км", AgeGenderGroup.W35);
    assertGroup("М45 16 кп", AgeGenderGroup.M45);
  }

  // Ветеранские группы до 80 лет (README, таблица ранга возрастной группы): Ж60, М65, Ж70, М75, Ж80 распознаются.
  @Test
  void veteranGroupsUpToEightyAreMapped() {
    assertGroup("Ж60 16 кп 4,600 км", AgeGenderGroup.W60);
    assertGroup("М65 16 кп", AgeGenderGroup.M65);
    assertGroup("Ж70 16 кп", AgeGenderGroup.W70);
    assertGroup("М75 16 кп", AgeGenderGroup.M75);
    assertGroup("Ж80 16 кп", AgeGenderGroup.W80);
  }

  // Строка «Ж21А» — особая группа (README, 4.1): отдельная группа, а не открытый класс и не ошибка разбора.
  @Test
  void specialWomenTwentyOneAGroupIsMapped() {
    assertGroup("Ж21А 16 кп 4,600 км", AgeGenderGroup.W21A);
  }

  // Строка «М21А» — такая же особая группа, как Ж21А (README, 4.1): отображается в M21A, а не в ошибку разбора.
  @Test
  void specialMenTwentyOneAGroupIsMapped() {
    assertGroup("М21А 16 кп 4,600 км", AgeGenderGroup.M21A);
  }

  // Строка «1 Тойвонен Евгений Александрович 06.08.2018 3ю Лидер 266 8 8 00:46:42 1»:
  // фамилия Тойвонен, имя Евгений, отчество Александрович (не сохраняется), год рождения из даты 06.08.2018 → 2018,
  // разряд 3ю (не сохраняется), команда Лидер, номер 266, баллы 8 и штраф 8 (не используются),
  // время 00:46:42 = 46 мин 42 с, место 1.
  @Test
  void finishedRowWithFullDateAndScoreColumnsIsParsed() {
    ParticipantResult participant = participantOf("1 Тойвонен Евгений Александрович 06.08.2018 3ю Лидер 266 8 8 00:46:42 1");

    assertEquals("Тойвонен", participant.lastName());
    assertEquals("Евгений", participant.firstName());
    assertEquals(2018, participant.birthYear());
    assertEquals("Лидер", participant.team());
    assertEquals(ParticipantStatus.FINISHED, participant.status());
    assertEquals(1, participant.place());
    assertEquals(Duration.ofMinutes(46).plusSeconds(42), participant.time());
  }

  // Строка «2 Гарамов Павел Алексеевич 16.11.2018  Лидер 723 0 н/с»: «н/с» — не стартовал, места и времени нет.
  // Двойной пробел перед командой возникает, когда разряд пуст, и на разбор не влияет: команда по-прежнему «Лидер».
  @Test
  void notStartedRowWithoutRankIsParsed() {
    ParticipantResult participant = participantOf("2 Гарамов Павел Алексеевич 16.11.2018  Лидер 723 0 н/с");

    assertEquals(ParticipantStatus.DID_NOT_START, participant.status());
    assertEquals("Лидер", participant.team());
    assertNull(participant.place());
    assertNull(participant.time());
  }

  // Строка «8 Жирина Евгения Максимовна 03.07.2017  Istoc 649 cнят»: «cнят» пишется латинской «c» — это сход (DNF).
  // Места и времени у схода нет.
  @Test
  void withdrawnRowWithLatinFirstLetterIsDnf() {
    ParticipantResult participant = participantOf("8 Жирина Евгения Максимовна 03.07.2017  Istoc 649 cнят");

    assertEquals(ParticipantStatus.DNF, participant.status());
    assertEquals("Istoc", participant.team());
    assertNull(participant.place());
  }

  // Год рождения может быть записан одним числом «2017» вместо даты: 2017 берётся как год рождения без пересчёта.
  @Test
  void birthYearWithoutDateIsParsed() {
    ParticipantResult participant = participantOf("4 Васильева Екатерина Александровна 2017 Istoc 714 00:26:24 4");

    assertEquals(2017, participant.birthYear());
    assertEquals(4, participant.place());
    assertEquals(Duration.ofMinutes(26).plusSeconds(24), participant.time());
  }

  // Команда может содержать пробелы и запятые: «Петрозаводск, лично» — целиком одна команда, а не набор слов.
  @Test
  void teamWithSpacesAndCommaIsKeptWhole() {
    ParticipantResult participant = participantOf("5 Иванов Иван Иванович 01.01.2010 Петрозаводск, лично 100 00:20:00 1");

    assertEquals("Петрозаводск, лично", participant.team());
  }

  // Отчество может быть заменено прочерком «-» или отсутствовать: в обоих случаях имя — «Иван», год — 2010.
  @Test
  void patronymicCanBeDashOrMissing() {
    ParticipantResult withDash = participantOf("1 Петров Иван - 01.01.2010 Лидер 1 00:10:00 1");
    ParticipantResult withoutPatronymic = participantOf("1 Петров Иван 01.01.2010 Лидер 1 00:10:00 1");

    assertEquals("Иван", withDash.firstName());
    assertEquals("Иван", withoutPatronymic.firstName());
    assertEquals(2010, withDash.birthYear());
    assertEquals(2010, withoutPatronymic.birthYear());
  }

  // Строка финишировавшего участника без места «1 Иванов Иван Иванович 01.01.2010 Лидер 835 00:15:30» — ошибка данных,
  // её находит доменный объект ParticipantResult; разбор формата пробрасывает IllegalArgumentException.
  @Test
  void finishedRowWithoutPlaceIsRejectedByDomainObject() {
    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> format.parseLine("1 Иванов Иван Иванович 01.01.2010 Лидер 835 00:15:30"));

    assertTrue(exception.getMessage().contains("место не указано"), exception.getMessage());
  }

  // Служебные строки шапки и подвала страницы, номер страницы, строка процентов и строка копирайта — не участники.
  // Заголовок колонок (в том числе с колонками баллов) тоже служебный.
  @Test
  void serviceLinesAreRecognized() {
    assertServiceLine("Квалификационный уровень соревнований: 2");
    assertServiceLine("2ю - 108% - 00:09:06    3р - 121% - 00:30:56");
    assertServiceLine("3");
    assertServiceLine("SFR event centre Copyright(C) Sportservice Ltd.          www.sportsystem.ru");
    assertServiceLine("Главный судья _______________ Михалко И.А. (СС1К) Главный секретарь _______________ Петухов А.Л. (СС1К)");
    assertServiceLine("Управление физической культуры, спорта и молодежной политики ");
    assertServiceLine("Федерация спортивного ориентирования Республики Карелия");
    assertServiceLine("МУ ДО «Спортивная школа № 2»");
    assertServiceLine("Первенство МУ ДО «СШ №2» по спортивному ориентированиюПервенство МУ ДО «СШ №2» по спортивному ориентированию");
    assertServiceLine("Золотая осень - 2025");
    assertServiceLine("Кросс - классика - общий старт (0830031811Я) Сулажгора, 27.09.2026");
    assertServiceLine("ПРОТОКОЛ РЕЗУЛЬТАТОВ");
    assertServiceLine("п/п Фамилия, Имя, Отчество Дата рожд. Разр. Команда Номер Баллы Штраф Итог Результат Место");
  }

  // Строка «OPEN 26 кп» открывает открытый класс, строки которого в ранг не входят.
  @Test
  void openClassHeaderIsRecognized() {
    ProtocolLine line = format.parseLine("OPEN 26 кп");

    assertInstanceOf(ProtocolLine.OpenClassHeader.class, line);
  }

  // Строка, которая не похожа ни на что, остаётся нераспознанной: её должен заметить вызывающий код.
  @Test
  void unknownLineIsUnrecognized() {
    assertInstanceOf(ProtocolLine.Unrecognized.class, format.parseLine("Непонятная строка"));
  }

  // Заголовок таблицы нового формата узнаётся по колонке «Дата рожд.», заголовок старого — нет.
  @Test
  void tableHeaderIsDetectedOnlyForBirthDateFormat() {
    assertTrue(format.isTableHeader("п/п Фамилия, Имя, Отчество Дата рожд. Разр. Команда Номер Результат Место"));
    assertFalse(format.isTableHeader("п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки"));
  }

  private void assertGroup(String line, AgeGenderGroup expected) {
    ProtocolLine.GroupHeader header = assertInstanceOf(ProtocolLine.GroupHeader.class, format.parseLine(line));

    assertEquals(expected, header.group());
  }

  private void assertServiceLine(String line) {
    assertInstanceOf(ProtocolLine.ServiceLine.class, format.parseLine(line), line);
  }

  private ParticipantResult participantOf(String line) {
    return assertInstanceOf(ProtocolLine.Participant.class, format.parseLine(line), line).result();
  }
}
