package ru.fsork.service;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ru.fsork.dto.AgeGenderGroup;

/**
 * Протокол с датой рождения, например «п/п Фамилия, Имя, Отчество Дата рожд. Разр. Команда Номер Баллы Результат Место».
 * Группы: «ДЕВОЧКИ (до 11 лет)» — возраст 10 (граница «до N» означает возраст N − 1), «ЖЕНЩИНЫ» — 21,
 * «Ж35» и «М45» — возраст из заголовка. Открытый класс «OPEN 26 кп» в ранге не участвует.
 */
class BirthDateProtocolFormat implements ProtocolFormat {

  private static final int ADULT_AGE = 21;
  private static final Set<String> FEMALE_TITLES = Set.of("ДЕВОЧКИ", "ДЕВУШКИ", "ЮНИОРКИ", "ЖЕНЩИНЫ");

  private static final Pattern TABLE_HEADER = Pattern.compile("п/п\\s+Фамилия, Имя, Отчество\\s+Дата рожд\\..*");

  // Заголовок группы, за которым может идти «N кп» и дистанция: «ДЕВОЧКИ (до 11 лет) 8 кп 1,400 км», «Ж35 16 кп».
  private static final Pattern GROUP_HEADER = Pattern.compile(
      "(?:(?<gender>[ЖМ])(?<age>\\d{2})(?<special>А)?"
      + "|(?<adult>ЖЕНЩИНЫ|МУЖЧИНЫ)"
      + "|(?<junior>ДЕВОЧКИ|ДЕВУШКИ|ЮНИОРКИ|МАЛЬЧИКИ|ЮНОШИ)\\s+\\(до\\s+(?<limit>\\d+)\\s+(?:лет|года)\\))"
      + "(?:\\s+\\d+\\s+кп(?:\\s.*)?)?");

  // Открытый класс «OPEN 26 кп» (или «О - КЛАСС», «О - КЛАСС 1»): его строки содержат колонки баллов и в ранг не входят.
  private static final Pattern OPEN_CLASS_HEADER = Pattern.compile(
      "(?:О\\s*-\\s*КЛАСС(?:\\s+\\d+)?|OPEN)(?:\\s+\\d+\\s+кп(?:\\s.*)?)?");

  // Служебные строки шапки и подвала каждой страницы PDF, которые повторяются между группами:
  //  - заголовок колонок (в том числе с колонками баллов открытого класса);
  //  - номер страницы; нормативы «2ю - 108% - 00:09:06»; уровень соревнований;
  //  - подвал «SFR event centre Copyright(C) Sportservice Ltd.» и подписи «Главный судья …»;
  //  - организаторы, название первенства/соревнования с кодом и датой, заголовок «ПРОТОКОЛ РЕЗУЛЬТАТОВ».
  private static final Pattern SERVICE_LINE = Pattern.compile(
      "п/п\\s+Фамилия, Имя, Отчество.*"
      + "|\\d+"
      + "|\\d+[а-яё]+ - \\d+%.*"
      + "|Квалификационный уровень соревнований:.*"
      + "|.*Copyright\\(C\\).*"
      + "|Главный судья.*"
      + "|Управление физической культуры.*"
      + "|Комитета социального развития.*"
      + "|Федерация спортивного ориентирования.*"
      + "|МУ ДО «.*»"
      + "|Открытые соревнования.*"
      + "|Муниципальные соревнования"
      + "|Золотая осень.*"
      + "|Первенство .*"
      + "|ПРОТОКОЛ РЕЗУЛЬТАТОВ"
      + "|.*\\(\\d+[А-ЯЁ]?\\).*\\d{2}\\.\\d{2}\\.\\d{4}");

  /*
   * Столбцы строки участника: п/п, фамилия, имя, отчество (из одного или нескольких слов, может быть «-» или отсутствовать),
   * дата рождения (ДД.ММ.ГГГГ или только год), разряд, команда (может быть пустой и содержать пробелы), номер участника,
   * до трёх числовых колонок (баллы, штраф, итог), результат и место. Отчество и числовые колонки не сохраняются.
   */
  private static final Pattern PARTICIPANT_LINE = Pattern.compile(
      "\\d+\\s+"
      + "(?<lastName>\\S+)\\s+"
      + "(?<firstName>[^\\d\\s]\\S*)"
      + "(?:\\s+[^\\d\\s]\\S*)*"
      + "\\s+(?:\\d{2}\\.\\d{2}\\.)?(?<birthYear>\\d{4})"
      + "(?:\\s+" + ResultColumns.SPORT_RANK_PATTERN + ")?"
      + "(?:\\s+(?<team>.*?))?"
      + "\\s+\\d+"
      + "(?:\\s+\\d+){0,3}"
      + "\\s+(?:"
      + "(?<time>(?<hours>\\d{2}):(?<minutes>[0-5]\\d):(?<seconds>[0-5]\\d))"
      + "|(?<notStarted>н/с)"
      + "|(?<withdrawn>[cс]нят)"
      + ")"
      + "(?:\\s+(?<place>\\d+))?"
      + "\\s*");

  @Override
  public boolean isTableHeader(String line) {
    return TABLE_HEADER.matcher(line).matches();
  }

  @Override
  public ProtocolLine parseLine(String line) {
    Matcher groupHeader = GROUP_HEADER.matcher(line);
    if (groupHeader.matches()) {
      return new ProtocolLine.GroupHeader(ageGroupOf(groupHeader));
    }
    if (OPEN_CLASS_HEADER.matcher(line).matches()) {
      return new ProtocolLine.OpenClassHeader();
    }
    if (SERVICE_LINE.matcher(line).matches()) {
      return new ProtocolLine.ServiceLine();
    }
    Matcher participant = PARTICIPANT_LINE.matcher(line);
    if (!participant.matches()) {
      return new ProtocolLine.Unrecognized();
    }
    return new ProtocolLine.Participant(ResultColumns.participantOf(participant,
        participant.group("firstName"),
        participant.group("lastName"),
        Integer.valueOf(participant.group("birthYear")),
        teamOf(participant)));
  }

  private static AgeGenderGroup ageGroupOf(Matcher header) {
    if (header.group("gender") != null) {
      String ageLabel = header.group("age") + (header.group("special") != null ? "А" : "");
      return ProtocolFormat.ageGroupOf(header.group("gender"), ageLabel);
    }
    if (header.group("adult") != null) {
      return ProtocolFormat.ageGroupOf(genderOf(header.group("adult")), ADULT_AGE);
    }
    String title = header.group("junior");
    return ProtocolFormat.ageGroupOf(genderOf(title), Integer.parseInt(header.group("limit")) - 1);
  }

  private static String genderOf(String title) {
    return FEMALE_TITLES.contains(title) ? "Ж" : "М";
  }

  private static String teamOf(Matcher participant) {
    String team = participant.group("team");
    return team == null ? "" : team;
  }
}
