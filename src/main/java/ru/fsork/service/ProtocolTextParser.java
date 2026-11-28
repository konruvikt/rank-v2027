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
  private final ParticipantCorrectionApplier correctionApplier = new ParticipantCorrectionApplier();

  /**
   * Разбирает текст протокола.
   * Строки до первой группы (название, дата, предупреждение) пропускаются.
   * Результаты дольше трёх часов и участники с годом рождения вне допуска своей группы пропускаются (см. {@link ProtocolResultValidator}).
   * Каждый пропущенный результат записывается в лог и в список {@link ParseResult#ignoredResults()}.
   * После разбора каждому оставшемуся участнику присваивается id из листа ранга, если его удалось сопоставить.
   *
   * Исправления из {@code corrections.txt} применяются после разбора строк и до проверок: исправленная строка
   * проходит те же проверки, что и исходная.
   *
   * @param fileName        имя файла, нужно только для сообщений и логов
   * @param text            текст протокола, полученный из PDF
   * @param competitionYear год соревнования, по нему проверяется год рождения участников
   * @param ratingSheets    ранг того же зачёта, по листам мужчин и женщин сопоставляются id
   * @param corrections     исправления из файла соревнования в порядке следования в файле; может быть пустым
   * @return группы в порядке следования в протоколе (открытый класс исключён), сообщения о проигнорированных
   *         результатах и описания применённых исправлений
   * @throws ProtocolException если строка не распознана, в протоколе нет ни одной группы или исправление не применимо
   */
  ParseResult parse(String fileName, String text, int competitionYear, RatingSheets ratingSheets,
      List<ParticipantCorrection> corrections) {
    ProtocolFormat format = formatDetector.detect(fileName, text);
    List<Section> sections = sectionsOf(format, fileName, text);
    if (sections.isEmpty()) {
      throw new ProtocolException("В протоколе «" + fileName + "» не найдено ни одной возрастной группы");
    }
    ParticipantCorrectionApplier.CorrectionResult corrected = correctionApplier.apply(corrections, groupsOf(sections));
    if (!corrected.descriptions().isEmpty()) {
      LOG.info("Применено исправлений из файла «" + ParticipantCorrectionsReader.FILE_NAME + "»: "
          + corrected.descriptions().size());
    }
    List<String> ignoredResults = new ArrayList<>();
    List<GroupResults> validGroups = validGroups(fileName, corrected.groups(), competitionYear, ignoredResults);
    List<String> participantIds = participantIdMapper.findParticipantIds(queriesOf(validGroups), ratingSheets);
    return new ParseResult(withParticipantIds(validGroups, participantIds), ignoredResults, corrected.descriptions());
  }

  /**
   * Разбирает текст протокола без исправлений.
   *
   * @see #parse(String, String, int, RatingSheets, List)
   */
  ParseResult parse(String fileName, String text, int competitionYear, RatingSheets ratingSheets) {
    return parse(fileName, text, competitionYear, ratingSheets, List.of());
  }

  private static List<GroupResults> groupsOf(List<Section> sections) {
    return sections.stream()
        .filter(section -> !section.isOpenClass())
        .map(section -> new GroupResults(section.ageGroup(), section.participants()))
        .toList();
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

  private List<GroupResults> validGroups(String fileName, List<GroupResults> groups, int competitionYear,
      List<String> ignoredResults) {
    long slowCount = groups.stream()
        .flatMap(group -> group.participants().stream())
        .filter(resultValidator::isSlow)
        .count();
    if (slowCount > 0) {
      ignore(ignoredResults, "Протокол «" + fileName + "»: проигнорировано результатов больше трёх часов: " + slowCount);
    }
    List<GroupResults> valid = new ArrayList<>();
    for (GroupResults group : groups) {
      List<ParticipantResult> kept = new ArrayList<>();
      for (ParticipantResult result : group.participants()) {
        if (resultValidator.isSlow(result)) {
          continue;
        }
        Optional<String> violation = resultValidator.ageGroupViolation(fileName, group.group(), result,
            competitionYear);
        if (violation.isPresent()) {
          ignore(ignoredResults, violation.get());
        } else {
          kept.add(result);
        }
      }
      valid.add(new GroupResults(group.group(), kept));
    }
    return valid;
  }

  private static void ignore(List<String> ignoredResults, String message) {
    LOG.warning(message);
    ignoredResults.add(message);
  }

  private static List<GroupResults> withParticipantIds(List<GroupResults> groups, List<String> participantIds) {
    List<GroupResults> result = new ArrayList<>();
    int nextIndex = 0;
    for (GroupResults group : groups) {
      List<ParticipantResult> participants = new ArrayList<>();
      for (ParticipantResult participant : group.participants()) {
        participants.add(participant.withParticipantId(participantIds.get(nextIndex++)));
      }
      result.add(new GroupResults(group.group(), participants));
    }
    return result;
  }

  private static List<ParticipantIdMapper.Query> queriesOf(List<GroupResults> groups) {
    return groups.stream()
        .flatMap(group -> group.participants().stream()
            .map(result -> new ParticipantIdMapper.Query(result.lastName(), result.firstName(), result.birthYear(),
                result.team(), group.group().gender())))
        .toList();
  }

  /**
   * Группы протокола, сообщения о проигнорированных результатах (для лога и листа «Метаданные») и описания
   * применённых исправлений из {@code corrections.txt}.
   */
  record ParseResult(List<GroupResults> groups, List<String> ignoredResults, List<String> appliedCorrections) {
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
