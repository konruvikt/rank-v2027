package ru.fsork.service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.RatingSheets;

/**
 * Разбор текста протокола на возрастные группы и строки участников.
 * Текст обрабатывается построчно: заголовок группы открывает новую группу, строки участников
 * добавляются в текущую группу, служебные строки пропускаются, всё остальное считается ошибкой.
 */
class ProtocolTextParser {

  // Заголовок группы: «Ж10RR», «М14», «Ж финал». Пол — кириллица (Ж/М), суффикс RR/RT — латиница и отбрасывается.
  private static final Pattern GROUP_HEADER = Pattern.compile(
      "(?<gender>[ЖМ])\\s*(?:(?<age>\\d{2})[A-Za-z]*|(?<final>финал))");

  // Открытый класс «О - КЛАСС» (или «OPEN») в ранге не участвует (README, 3.2), его таблица имеет другие столбцы.
  private static final Pattern OPEN_CLASS_HEADER = Pattern.compile("(?:О\\s*-\\s*КЛАСС|OPEN)");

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
  private final ParticipantIdMapper participantIdMapper = new ParticipantIdMapper();

  /**
   * Разбирает текст протокола.
   * Строки до первой группы (название, дата, предупреждение) пропускаются.
   * После разбора каждому участнику присваивается id из листа ранга, если его удалось сопоставить.
   *
   * @param fileName    имя файла, нужно только для сообщений об ошибках
   * @param text        текст протокола, полученный из PDF
   * @param ratingSheets ранг того же зачёта, по листам мужчин и женщин сопоставляются id
   * @return группы в порядке следования в протоколе; открытый класс исключён
   * @throws ProtocolException если строка не распознана или в протоколе нет ни одной группы
   */
  List<GroupResults> parse(String fileName, String text, RatingSheets ratingSheets) {
    List<Section> sections = new ArrayList<>();
    Section current = null;
    String[] lines = text.split("\\R");
    for (int index = 0; index < lines.length; index++) {
      int lineNumber = index + 1;
      String line = lines[index].strip();
      if (line.isEmpty()) {
        continue;
      }
      Matcher groupHeader = GROUP_HEADER.matcher(line);
      if (groupHeader.matches()) {
        current = new Section(ageGroupOf(groupHeader, fileName, lineNumber, line));
        sections.add(current);
      } else if (OPEN_CLASS_HEADER.matcher(line).matches()) {
        current = new Section(null);
        sections.add(current);
      } else if (current == null || SERVICE_LINE.matcher(line).matches()
          || RESERVE_LINE.matcher(line).matches() || current.isOpenClass()) {
        continue;
      } else {
        current.participants().add(participantOf(line, fileName, lineNumber));
      }
    }
    if (sections.isEmpty()) {
      throw new ProtocolException("В протоколе «" + fileName + "» не найдено ни одной возрастной группы");
    }
    List<Section> groupSections = sections.stream()
        .filter(section -> !section.isOpenClass())
        .toList();
    List<String> participantIds = participantIdMapper.findParticipantIds(queriesOf(groupSections), ratingSheets);
    List<GroupResults> groups = new ArrayList<>();
    int nextIndex = 0;
    for (Section section : groupSections) {
      List<ParticipantResult> participants = new ArrayList<>();
      for (ParticipantResult result : section.participants()) {
        participants.add(result.withParticipantId(participantIds.get(nextIndex++)));
      }
      groups.add(new GroupResults(section.ageGroup(), participants));
    }
    return groups;
  }

  private static List<ParticipantIdMapper.Query> queriesOf(List<Section> groupSections) {
    return groupSections.stream()
        .flatMap(section -> section.participants().stream()
            .map(result -> new ParticipantIdMapper.Query(result.lastName(), result.firstName(), result.birthYear(),
                result.team(), section.ageGroup().gender())))
        .toList();
  }

  private static AgeGroup ageGroupOf(Matcher header, String fileName, int lineNumber, String line) {
    String gender = header.group("gender");
    String age = header.group("final") != null ? "21" : header.group("age");
    String prefix = gender.equals("Ж") ? "W" : "M";
    try {
      return AgeGroup.valueOf(prefix + age);
    } catch (IllegalArgumentException e) {
      throw new ProtocolException(fileName, lineNumber, line,
          "неизвестная возрастная группа «" + gender + age + "»");
    }
  }

  private ParticipantResult participantOf(String line, String fileName, int lineNumber) {
    try {
      return participantLineParser.parse(line).orElseThrow(() -> new ProtocolException(fileName, lineNumber, line,
          "строка не похожа ни на участника, ни на заголовок группы или служебную строку"));
    } catch (IllegalArgumentException e) {
      throw new ProtocolException(fileName, lineNumber, line, e.getMessage());
    }
  }

  /**
   * Группа протокола и её участники. У открытого класса {@code ageGroup} равен null.
   */
  private record Section(AgeGroup ageGroup, List<ParticipantResult> participants) {

    Section(AgeGroup ageGroup) {
      this(ageGroup, new ArrayList<>());
    }

    boolean isOpenClass() {
      return ageGroup == null;
    }
  }
}
