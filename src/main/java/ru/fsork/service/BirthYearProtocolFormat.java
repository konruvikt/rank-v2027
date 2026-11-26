package ru.fsork.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ru.fsork.dto.AgeGenderGroup;

/**
 * Протокол с годом рождения в колонке «Г.р», например «п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки».
 * Группа задаётся заголовками вида «Ж10RR», «М14», «Ж финал».
 */
class BirthYearProtocolFormat implements ProtocolFormat {

  // Заголовок группы: «Ж10RR», «М14», «Ж21А», «Ж финал». Пол — кириллица (Ж/М), суффикс RR/RT — латиница и отбрасывается.
  // «А» после возраста (Ж21А) — особая группа, см. README 4.1.
  private static final Pattern GROUP_HEADER = Pattern.compile(
      "(?<gender>[ЖМ])\\s*(?:(?<age>\\d{2})(?<special>А)?[A-Za-z]*|(?<final>финал))");

  // Открытый класс «О - КЛАСС» (или «OPEN») в ранге не участвует (README, 3.2), его таблица имеет другие столбцы.
  // Допускается номер после названия, например «О - КЛАСС 1».
  private static final Pattern OPEN_CLASS_HEADER = Pattern.compile("(?:О\\s*-\\s*КЛАСС|OPEN)(?:\\s+\\d+)?");

  private static final Pattern TABLE_HEADER = Pattern.compile("п/п\\s+Фамилия, Имя\\s+Г\\.р.*");

  // Служебные строки, которые повторяются на страницах PDF и не содержат данных участников:
  //  - заголовок колонок «п/п Фамилия, Имя Г.р Разр. …»;
  //  - шапка «22.11.2026, 12:25 адрес.html» и подвал «адрес.html 1/9» (номер страницы в конце);
  //  - строка копирайта в конце протокола.
  private static final Pattern SERVICE_LINE = Pattern.compile(
      "п/п\\s+Фамилия, Имя.*"
      + "|(?:\\d{2}\\.\\d{2}\\.\\d{4},\\s+\\d{2}:\\d{2}\\s+)?\\S*\\.html(?:\\s+\\d+/\\d+)?"
      + "|.*Copyright \\(C\\).*");

  // Резервный участник: «13 РЕРЕЗВ 733 н/с». Он не стартует в зачёт, поэтому строку пропускаем.
  private static final Pattern RESERVE_LINE = Pattern.compile("\\d+\\s+РЕРЕЗВ(?:\\s.*)?");

  private final ParticipantLineParser participantLineParser = new ParticipantLineParser();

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
    if (SERVICE_LINE.matcher(line).matches() || RESERVE_LINE.matcher(line).matches()) {
      return new ProtocolLine.ServiceLine();
    }
    return participantLineParser.parse(line)
        .<ProtocolLine>map(ProtocolLine.Participant::new)
        .orElseGet(ProtocolLine.Unrecognized::new);
  }

  private static AgeGenderGroup ageGroupOf(Matcher header) {
    String gender = header.group("gender");
    if (header.group("final") != null) {
      return ProtocolFormat.ageGroupOf(gender, 21);
    }
    String ageLabel = header.group("age") + (header.group("special") != null ? "А" : "");
    return ProtocolFormat.ageGroupOf(gender, ageLabel);
  }
}
