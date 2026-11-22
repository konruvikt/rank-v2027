package ru.fsork.service;

import java.time.Duration;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;

/**
 * Разбор строки таблицы участников протокола.
 * Пример строки: «2 Вангонен Полина 2016 1ю Лидер 835 00:15:30 1 40».
 */
class ParticipantLineParser {

  /*
   * Столбцы строки по порядку: п/п, фамилия, имя, год рождения, разряд и команда, номер, результат,
   * место, отставание, очки. Нужны фамилия, имя, номер, результат и место; остальные столбцы пропускаются.
   * Строка должна совпасть целиком (Matcher.matches), поэтому заголовки групп и служебные строки не подходят.
   */
  private static final Pattern PARTICIPANT_LINE = Pattern.compile(
      "\\d+\\s+"                                    // порядковый номер строки (п/п), в результат не попадает
      + "(?<lastName>\\S+)"                         // фамилия — одно слово без пробелов
      + "(?:\\s+(?<firstName>[^\\d\\s]\\S*))?"      // имя: начинается не с цифры; у резервов («РЕРЕЗВ 733 н/с») его нет
      + "(?:\\s+(?<birthYear>\\d+))?"               // год рождения; может отсутствовать, а может быть испорчен (например, «21986»)
      + "(?:\\s+(?<rank>\\d[а-яёА-ЯЁ]|кмс|мс)(?=\\s))?" // разряд: 1ю, 2р, кмс и т.п.; за ним обязательно пробел
      + "(?:\\s+(?<team>.*?))?"                     // команда (может содержать пробелы, дефисы, цифры), может отсутствовать
      + "\\s+\\d+"                                  // номер участника из протокола не используется: id присваивается при сопоставлении с рейтингом
      + "\\s+(?:"
      + "(?<time>(?<hours>\\d{2}):(?<minutes>[0-5]\\d):(?<seconds>[0-5]\\d))"  // финиш: чч:мм:сс
      + "|(?<notStarted>н/с)"                       // н/с — не стартовал (кириллица)
      + "|(?<withdrawn>[cс]нят)"                    // снят — сход; первая буква может быть латинской «c» из PDF
      + ")"
      + "(?:\\s+(?<place>\\d+))?"                   // место: есть только у финишировавших
      + "(?:\\s+\\+\\d+:\\d{2})?"                   // отставание от лидера вида «+2:06» или «+62:04»
      + "(?:\\s+\\d+)?"                             // очки — в расчёте рейтинга не используются
      + "\\s*");

  /**
   * Разбирает строку участника.
   *
   * @return результат участника с незаполненным id; пустой Optional, если строка не похожа на строку участника
   * @throws IllegalArgumentException если данные участника противоречивы (например, финиш без места)
   */
  Optional<ParticipantResult> parse(String line) {
    Matcher matcher = PARTICIPANT_LINE.matcher(line.strip());
    if (!matcher.matches()) {
      return Optional.empty();
    }
    ParticipantStatus status = statusOf(matcher);
    return Optional.of(new ParticipantResult(
        null,
        firstNameOf(matcher),
        matcher.group("lastName"),
        birthYearOf(matcher),
        teamOf(matcher),
        status,
        placeOf(matcher),
        status == ParticipantStatus.FINISHED ? timeOf(matcher) : null));
  }

  // Год рождения — ровно четыре цифры; другой числовой токен считается испорченным и не сохраняется.
  private static Integer birthYearOf(Matcher matcher) {
    String birthYear = matcher.group("birthYear");
    return birthYear != null && birthYear.length() == 4 ? Integer.valueOf(birthYear) : null;
  }

  private static String teamOf(Matcher matcher) {
    String team = matcher.group("team");
    return team == null ? "" : team;
  }

  private static ParticipantStatus statusOf(Matcher matcher) {
    if (matcher.group("time") != null) {
      return ParticipantStatus.FINISHED;
    }
    if (matcher.group("notStarted") != null) {
      return ParticipantStatus.DID_NOT_START;
    }
    return ParticipantStatus.DNF;
  }

  private static String firstNameOf(Matcher matcher) {
    String firstName = matcher.group("firstName");
    return firstName == null ? "" : firstName;
  }

  private static Integer placeOf(Matcher matcher) {
    String place = matcher.group("place");
    return place == null ? null : Integer.valueOf(place);
  }

  private static Duration timeOf(Matcher matcher) {
    return Duration.ofHours(Integer.parseInt(matcher.group("hours")))
        .plusMinutes(Integer.parseInt(matcher.group("minutes")))
        .plusSeconds(Integer.parseInt(matcher.group("seconds")));
  }
}
