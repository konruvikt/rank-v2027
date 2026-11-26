package ru.fsork.service;

import java.time.Duration;
import java.util.regex.Matcher;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.SportRank;

/**
 * Общие столбцы результата, которые одинаковы во всех форматах протокола: статус, место и время финиша.
 * Регулярное выражение строки должно содержать группы {@code time}, {@code hours}, {@code minutes},
 * {@code seconds}, {@code notStarted}, {@code withdrawn}, {@code place} и {@code rank} (разряд, может отсутствовать).
 */
final class ResultColumns {

  /**
   * Разряд или звание участника в колонке «Разр.». Группа {@code rank}; за ней обязательно пробел.
   */
  static final String SPORT_RANK_PATTERN = "(?<rank>\\d[а-яёА-ЯЁ]|[123]|(?iu:змс|мсмк|кмс|мс))(?=\\s)";

  private ResultColumns() {
  }

  static ParticipantResult participantOf(Matcher matcher, String firstName, String lastName, Integer birthYear,
      String team) {
    ParticipantStatus status = statusOf(matcher);
    return new ParticipantResult(
        null,
        firstName,
        lastName,
        birthYear,
        team,
        sportRankOf(matcher),
        status,
        placeOf(matcher),
        status == ParticipantStatus.FINISHED ? timeOf(matcher) : null);
  }

  // Неизвестный разряд (например, «2р») не входит в таблицу и не сохраняется.
  private static SportRank sportRankOf(Matcher matcher) {
    String rank = matcher.group("rank");
    return rank == null ? null : SportRank.findByLabel(rank).orElse(null);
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
