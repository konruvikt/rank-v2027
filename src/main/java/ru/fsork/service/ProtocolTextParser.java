package ru.fsork.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.RatingSheets;

/**
 * Разбор текста протокола на возрастные группы и строки участников.
 * Формат протокола определяется по заголовку таблицы ({@link ProtocolFormatDetector}), затем каждая строка
 * распознаётся форматом. Заголовок группы открывает новую группу, строки участников добавляются в текущую группу,
 * служебные строки пропускаются, всё остальное внутри группы считается ошибкой.
 */
class ProtocolTextParser {

  private static final Logger LOG = Logger.getLogger(ProtocolTextParser.class.getName());

  private final ProtocolFormatDetector formatDetector = new ProtocolFormatDetector();
  private final ParticipantIdMapper participantIdMapper = new ParticipantIdMapper();
  private final ProtocolResultValidator resultValidator = new ProtocolResultValidator();

  /**
   * Разбирает текст протокола.
   * Строки до первой группы (название, дата, предупреждение) пропускаются.
   * Результаты дольше трёх часов и участники с годом рождения вне допуска своей группы пропускаются (см. {@link ProtocolResultValidator}).
   * Каждый пропущенный результат записывается в лог и в список {@link ParseResult#ignoredResults()}.
   * После разбора каждому оставшемуся участнику присваивается id из листа ранга, если его удалось сопоставить.
   *
   * @param fileName        имя файла, нужно только для сообщений и логов
   * @param text            текст протокола, полученный из PDF
   * @param competitionYear год соревнования, по нему проверяется год рождения участников
   * @param ratingSheets    ранг того же зачёта, по листам мужчин и женщин сопоставляются id
   * @return группы в порядке следования в протоколе (открытый класс исключён) и сообщения о проигнорированных результатах
   * @throws ProtocolException если строка не распознана или в протоколе нет ни одной группы
   */
  ParseResult parse(String fileName, String text, int competitionYear, RatingSheets ratingSheets) {
    ProtocolFormat format = formatDetector.detect(fileName, text);
    List<Section> sections = sectionsOf(format, fileName, text);
    if (sections.isEmpty()) {
      throw new ProtocolException("В протоколе «" + fileName + "» не найдено ни одной возрастной группы");
    }
    List<String> ignoredResults = new ArrayList<>();
    List<Section> groupSections = validSections(fileName, sections, competitionYear, ignoredResults);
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
    return new ParseResult(groups, ignoredResults);
  }

  private static List<Section> sectionsOf(ProtocolFormat format, String fileName, String text) {
    List<Section> sections = new ArrayList<>();
    Section current = null;
    String[] lines = text.split("\\R");
    for (int index = 0; index < lines.length; index++) {
      int lineNumber = index + 1;
      String line = lines[index].strip();
      if (line.isEmpty()) {
        continue;
      }
      ProtocolLine parsed = parseLine(format, fileName, lineNumber, line);
      switch (parsed) {
        case ProtocolLine.GroupHeader header -> {
          current = new Section(header.group());
          sections.add(current);
        }
        case ProtocolLine.OpenClassHeader _ -> {
          current = new Section(null);
          sections.add(current);
        }
        case ProtocolLine.Participant participant -> {
          if (current != null && !current.isOpenClass()) {
            current.participants().add(participant.result());
          }
        }
        case ProtocolLine.ServiceLine _ -> {
        }
        case ProtocolLine.Unrecognized _ -> {
          if (current != null && !current.isOpenClass()) {
            throw new ProtocolException(fileName, lineNumber, line,
                "строка не похожа ни на участника, ни на заголовок группы или служебную строку");
          }
        }
      }
    }
    return sections;
  }

  private static ProtocolLine parseLine(ProtocolFormat format, String fileName, int lineNumber, String line) {
    try {
      return format.parseLine(line);
    } catch (IllegalArgumentException e) {
      throw new ProtocolException(fileName, lineNumber, line, e.getMessage());
    }
  }

  private List<Section> validSections(String fileName, List<Section> sections, int competitionYear,
      List<String> ignoredResults) {
    List<Section> groupSections = sections.stream()
        .filter(section -> !section.isOpenClass())
        .toList();
    long slowCount = groupSections.stream()
        .flatMap(section -> section.participants().stream())
        .filter(resultValidator::isSlow)
        .count();
    if (slowCount > 0) {
      ignore(ignoredResults, "Протокол «" + fileName + "»: проигнорировано результатов больше трёх часов: " + slowCount);
    }
    List<Section> valid = new ArrayList<>();
    for (Section section : groupSections) {
      List<ParticipantResult> kept = new ArrayList<>();
      for (ParticipantResult result : section.participants()) {
        if (resultValidator.isSlow(result)) {
          continue;
        }
        Optional<String> violation = resultValidator.ageGroupViolation(fileName, section.ageGroup(), result,
            competitionYear);
        if (violation.isPresent()) {
          ignore(ignoredResults, violation.get());
        } else {
          kept.add(result);
        }
      }
      valid.add(new Section(section.ageGroup(), kept));
    }
    return valid;
  }

  private static void ignore(List<String> ignoredResults, String message) {
    LOG.warning(message);
    ignoredResults.add(message);
  }

  private static List<ParticipantIdMapper.Query> queriesOf(List<Section> groupSections) {
    return groupSections.stream()
        .flatMap(section -> section.participants().stream()
            .map(result -> new ParticipantIdMapper.Query(result.lastName(), result.firstName(), result.birthYear(),
                result.team(), section.ageGroup().gender())))
        .toList();
  }

  /**
   * Группы протокола и сообщения о проигнорированных результатах (для лога и листа «Метаданные»).
   */
  record ParseResult(List<GroupResults> groups, List<String> ignoredResults) {
  }

  /**
   * Группа протокола и её участники. У открытого класса {@code ageGroup} равен null.
   */
  private record Section(AgeGenderGroup ageGroup, List<ParticipantResult> participants) {

    Section(AgeGenderGroup ageGroup) {
      this(ageGroup, new ArrayList<>());
    }

    boolean isOpenClass() {
      return ageGroup == null;
    }
  }
}
