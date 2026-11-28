package ru.fsork.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;

/**
 * Применяет исправления из {@code corrections.txt} к результатам протокола по порядку их следования в файле.
 * Участник ищется в группе исправления: не меньше {@link ParticipantCorrection#MIN_MATCHING_OLD_VALUES} старых значений
 * из old_values должны совпасть с текущими (без учёта регистра). Ровно один подходящий участник исправляется;
 * ноль или больше одного — ошибка.
 */
class ParticipantCorrectionApplier {

  private static final String EMPTY_VALUE = "пусто";
  private static final String FILE_LABEL = "«" + ParticipantCorrectionsReader.FILE_NAME + "»";

  private final ParticipantEditor editor = new ParticipantEditor();

  /**
   * @param groups результаты групп после разбора протокола
   * @param corrections исправления в порядке следования в файле
   * @return группы с исправленными участниками и описания применённых исправлений
   * @throws ProtocolException если исправление не находит ровно одного участника или содержит некорректное значение
   */
  CorrectionResult apply(List<ParticipantCorrection> corrections, List<GroupResults> groups) {
    List<GroupResults> result = new ArrayList<>(groups);
    List<String> descriptions = new ArrayList<>();
    for (ParticipantCorrection correction : corrections) {
      descriptions.add(applyOne(correction, result));
    }
    return new CorrectionResult(result, descriptions);
  }

  private String applyOne(ParticipantCorrection correction, List<GroupResults> groups) {
    try {
      Match match = singleMatchOf(correction, groups);
      List<ParticipantResult> participants = new ArrayList<>(groups.get(match.groupIndex()).participants());
      ParticipantResult before = participants.get(match.participantIndex());
      ParticipantResult after = editor.edit(before, correction.newValues());
      participants.set(match.participantIndex(), after);
      List<ParticipantResult> shifted = leftFinish(before, after)
          ? PlaceShifter.shiftAfterWithdrawal(participants, before.place())
          : participants;
      replace(groups, match.groupIndex(), shifted);
      return describe(correction, before, after, shiftsOf(participants, shifted, match.participantIndex()));
    } catch (IllegalArgumentException e) {
      throw new ProtocolException("Исправление №" + correction.number() + " из файла " + FILE_LABEL
          + " не применено: " + e.getMessage());
    }
  }

  private static boolean leftFinish(ParticipantResult before, ParticipantResult after) {
    return before.status() == ParticipantStatus.FINISHED && before.place() != null && after.place() == null;
  }

  // Участник подходит, если совпало не меньше MIN_MATCHING_OLD_VALUES старых значений. Подходящий участник должен быть
  // ровно один: если подходят несколько, выбрать однозначно нельзя.
  private static Match singleMatchOf(ParticipantCorrection correction, List<GroupResults> groups) {
    List<Match> candidates = new ArrayList<>();
    for (int groupIndex = 0; groupIndex < groups.size(); groupIndex++) {
      GroupResults group = groups.get(groupIndex);
      if (group.group() != correction.group()) {
        continue;
      }
      for (int participantIndex = 0; participantIndex < group.participants().size(); participantIndex++) {
        int score = matchingCount(group.participants().get(participantIndex), correction.oldValues());
        if (score >= ParticipantCorrection.MIN_MATCHING_OLD_VALUES) {
          candidates.add(new Match(groupIndex, participantIndex));
        }
      }
    }
    if (candidates.isEmpty()) {
      throw new IllegalArgumentException("нет участника группы " + correction.group().label()
          + " с совпадением не менее " + ParticipantCorrection.MIN_MATCHING_OLD_VALUES + " старых значений");
    }
    if (candidates.size() > 1) {
      throw new IllegalArgumentException("несколько участников группы " + correction.group().label()
          + " подходят под старые значения: уточните поиск, например добавьте имя");
    }
    return candidates.get(0);
  }

  private static int matchingCount(ParticipantResult participant, Map<CorrectionField, String> oldValues) {
    return (int) oldValues.entrySet().stream()
        .filter(entry -> entry.getKey().currentValue(participant).equalsIgnoreCase(entry.getValue()))
        .count();
  }

  private static void replace(List<GroupResults> groups, int groupIndex, List<ParticipantResult> participants) {
    GroupResults group = groups.get(groupIndex);
    groups.set(groupIndex, new GroupResults(group.group(), participants));
  }

  // Старые значения берутся из состояния до этого исправления, новые — из текста файла (пустое показывается как «пусто»).
  // Место, очищенное автоматически при снятии или н/с, и сдвиги мест других участников попадают в ту же строку отдельно:
  // в тексте файла их может не быть.
  private static String describe(ParticipantCorrection correction, ParticipantResult before, ParticipantResult after,
      List<String> shifts) {
    StringJoiner description = new StringJoiner("; ", "группа " + correction.group().label() + "; "
        + before.lastName() + " " + before.firstName() + "; ", "");
    for (Map.Entry<CorrectionField, String> entry : correction.newValues().entrySet()) {
      CorrectionField field = entry.getKey();
      description.add(field.title().toLowerCase(Locale.ROOT) + " «" + shown(field.currentValue(before))
          + "» → «" + shown(entry.getValue()) + "»");
    }
    if (!correction.newValues().containsKey(CorrectionField.PLACE)) {
      String oldPlace = CorrectionField.PLACE.currentValue(before);
      String newPlace = CorrectionField.PLACE.currentValue(after);
      if (!oldPlace.equals(newPlace)) {
        description.add(CorrectionField.PLACE.title().toLowerCase(Locale.ROOT) + " «" + shown(oldPlace)
            + "» → «" + shown(newPlace) + "»");
      }
    }
    if (!shifts.isEmpty()) {
      description.add("места после снятого сдвинуты: " + String.join(", ", shifts));
    }
    return description.toString();
  }

  // Участники, у которых место изменилось из-за сдвига (кроме исправляемого), в виде «Фамилия Имя «было» → «стало»».
  private static List<String> shiftsOf(List<ParticipantResult> before, List<ParticipantResult> after, int skippedIndex) {
    List<String> shifts = new ArrayList<>();
    for (int index = 0; index < before.size(); index++) {
      ParticipantResult previous = before.get(index);
      ParticipantResult current = after.get(index);
      if (index != skippedIndex && !Objects.equals(previous.place(), current.place())) {
        shifts.add(current.lastName() + " " + current.firstName() + " «" + previous.place() + "» → «"
            + current.place() + "»");
      }
    }
    return shifts;
  }

  private static String shown(String value) {
    return value.isEmpty() ? EMPTY_VALUE : value;
  }

  /**
   * Итог применения исправлений.
   *
   * @param groups       группы с исправленными участниками
   * @param descriptions описания применённых исправлений, по одному на исправление
   */
  record CorrectionResult(List<GroupResults> groups, List<String> descriptions) {
  }

  private record Match(int groupIndex, int participantIndex) {
  }
}
