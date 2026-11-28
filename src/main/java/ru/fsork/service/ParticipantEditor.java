package ru.fsork.service;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.SportRank;

/**
 * Применяет новые значения исправления к результату участника и проверяет, что итоговая строка непротиворечива:
 * у финишировавшего участника есть место и время, у снятого или не стартовавшего места нет.
 * Ошибки бросаются как {@link IllegalArgumentException} с текстом на русском языке.
 */
final class ParticipantEditor {

  private static final Pattern BIRTH_YEAR = Pattern.compile("\\d{4}");
  private static final Pattern PLACE = Pattern.compile("[1-9]\\d{0,5}");
  private static final Pattern TIME = Pattern.compile("(?<hours>\\d{2}):(?<minutes>[0-5]\\d):(?<seconds>[0-5]\\d)");
  private static final Pattern WITHDRAWN = Pattern.compile("[cс]нят", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
  private static final String NOT_STARTED = "н/с";

  /**
   * @param participant  найденный участник до исправления
   * @param newValues    поля, которые нужно заменить
   * @return участник с исправленными значениями; id сохраняется
   * @throws IllegalArgumentException если значение некорректно или строка стала противоречивой
   */
  ParticipantResult edit(ParticipantResult participant, Map<CorrectionField, String> newValues) {
    Objects.requireNonNull(participant, "Участник не указан");
    Editing editing = new Editing(participant);
    for (Map.Entry<CorrectionField, String> entry : newValues.entrySet()) {
      apply(entry.getKey(), entry.getValue(), editing);
    }
    return editing.toResult();
  }

  private static void apply(CorrectionField field, String value, Editing editing) {
    switch (field) {
      case LAST_NAME -> editing.lastName = nameOf(value);
      case FIRST_NAME -> editing.firstName = value;
      case BIRTH_YEAR -> editing.birthYear = birthYearOf(value);
      case TEAM -> editing.team = value;
      case SPORT_RANK -> editing.sportRank = sportRankOf(value);
      case RESULT -> resultOf(value, editing);
      case PLACE -> {
        editing.place = placeOf(value);
        editing.placeGiven = true;
      }
    }
  }

  private static String nameOf(String value) {
    if (value.isEmpty()) {
      throw new IllegalArgumentException("Фамилия не может быть пустой");
    }
    return value;
  }

  private static Integer birthYearOf(String value) {
    if (value.isEmpty()) {
      return null;
    }
    if (!BIRTH_YEAR.matcher(value).matches()) {
      throw new IllegalArgumentException("Год рождения «" + value + "» должен состоять из четырёх цифр или быть пустым");
    }
    return Integer.valueOf(value);
  }

  private static SportRank sportRankOf(String value) {
    if (value.isEmpty()) {
      return null;
    }
    return SportRank.findByLabel(value).orElseThrow(() -> new IllegalArgumentException(
        "Разряд «" + value + "» не входит в таблицу разрядов: ЗМС, МСМК, МС, КМС, 1, 2, 3, 1Ю, 2Ю, 3Ю"));
  }

  private static void resultOf(String value, Editing editing) {
    if (value.isEmpty()) {
      throw new IllegalArgumentException("Результат не может быть пустым: укажите время ЧЧ:ММ:СС, «н/с» или «снят»");
    }
    if (value.equalsIgnoreCase(NOT_STARTED)) {
      editing.status = ParticipantStatus.DID_NOT_START;
      editing.time = null;
      return;
    }
    if (WITHDRAWN.matcher(value).matches()) {
      editing.status = ParticipantStatus.DNF;
      editing.time = null;
      return;
    }
    Matcher matcher = TIME.matcher(value);
    if (!matcher.matches()) {
      throw new IllegalArgumentException("Результат «" + value
          + "» не распознан: ожидается время ЧЧ:ММ:СС, «н/с» или «снят»");
    }
    Duration time = Duration.ofHours(Integer.parseInt(matcher.group("hours")))
        .plusMinutes(Integer.parseInt(matcher.group("minutes")))
        .plusSeconds(Integer.parseInt(matcher.group("seconds")));
    if (time.isZero()) {
      throw new IllegalArgumentException("Результат «" + value + "» должен быть больше нуля");
    }
    editing.status = ParticipantStatus.FINISHED;
    editing.time = time;
  }

  private static Integer placeOf(String value) {
    if (value.isEmpty()) {
      return null;
    }
    if (!PLACE.matcher(value).matches()) {
      throw new IllegalArgumentException("Место «" + value + "» должно быть целым числом от 1 или быть пустым");
    }
    return Integer.valueOf(value);
  }

  // Изменяемое состояние одного участника: поля заполняются по очереди, итоговая проверка — в toResult().
  private static final class Editing {

    private final ParticipantResult original;
    private String lastName;
    private String firstName;
    private Integer birthYear;
    private String team;
    private SportRank sportRank;
    private ParticipantStatus status;
    private Integer place;
    private boolean placeGiven;
    private Duration time;

    private Editing(ParticipantResult original) {
      this.original = original;
      this.lastName = original.lastName();
      this.firstName = original.firstName();
      this.birthYear = original.birthYear();
      this.team = original.team();
      this.sportRank = original.sportRank();
      this.status = original.status();
      this.place = original.place();
      this.time = original.time();
    }

    private ParticipantResult toResult() {
      if (status == ParticipantStatus.FINISHED && place == null) {
        throw new IllegalArgumentException("Место не указано у финишировавшего участника: укажите «Место» в этом же исправлении");
      }
      if (status != ParticipantStatus.FINISHED) {
        if (placeGiven && place != null) {
          throw new IllegalArgumentException("Место «" + place + "» указано у участника без финиша: "
              + "уберите «Место» из этого исправления, оно очищается автоматически");
        }
        place = null;
      }
      return new ParticipantResult(original.participantId(), firstName, lastName, birthYear, team, sportRank,
          status, place, time);
    }
  }
}
