package ru.fsork.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Logger;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheets;

/**
 * Сопоставление участника протокола с участником текущего рейтинга.
 * Пол выбирает лист рейтинга, поэтому в поиске участвуют только записи того же пола. Поиск идёт по этапам, первый найденный результат выигрывает:
 * <ol>
 *   <li>пол, фамилия, имя, год рождения (команда не учитывается);</li>
 *   <li>пол и три параметра из фамилии, имени, года рождения и команды; на этом этапе пропускается один из них.</li>
 * </ol>
 * Если на этапе найдено больше одной записи, результат не определён: возвращаем null и логируем записи.
 */
class ParticipantIdMapper {

  private static final Logger LOG = Logger.getLogger(ParticipantIdMapper.class.getName());

  private static final List<Set<Criterion>> SEARCH_STAGES = List.of(
      Set.of(Criterion.LAST_NAME, Criterion.FIRST_NAME, Criterion.BIRTH_YEAR),
      Set.of(Criterion.LAST_NAME, Criterion.BIRTH_YEAR, Criterion.TEAM),
      Set.of(Criterion.FIRST_NAME, Criterion.BIRTH_YEAR, Criterion.TEAM),
      Set.of(Criterion.LAST_NAME, Criterion.FIRST_NAME, Criterion.TEAM));

  /**
   * Ищет id участника в листе рейтинга.
   *
   * @param lastName    фамилия из протокола
   * @param firstName   имя из протокола, может быть пустым
   * @param birthYear   год рождения, может быть null, если в протоколе его нет
   * @param team        команда из протокола, пустая строка, если её нет
   * @param gender      пол участника, по нему выбирается лист рейтинга
   * @param ratingSheets рейтинг того же зачёта
   * @return id найденного участника, или null, если участник не найден или найдено несколько записей
   */
  String findParticipantId(String lastName, String firstName, Integer birthYear, String team, Gender gender,
      RatingSheets ratingSheets) {
    Objects.requireNonNull(ratingSheets, "Рейтинг зачёта не указан");
    Query query = new Query(lastName, firstName, birthYear, team, gender);
    List<RatingEntry> sheetEntries = ratingSheets.sheetOf(gender).entries();
    for (Set<Criterion> criteria : SEARCH_STAGES) {
      List<RatingEntry> found = sheetEntries.stream()
          .filter(entry -> query.matches(entry, criteria))
          .toList();
      if (found.size() == 1) {
        return found.getFirst().participantId();
      }
      if (found.size() > 1) {
        LOG.warning(ambiguityMessage(query, found));
        return null;
      }
    }
    return null;
  }

  private static String ambiguityMessage(Query query, List<RatingEntry> found) {
    String foundEntries = found.stream()
        .map(entry -> "id «" + entry.participantId() + "» (" + entry.lastName() + " " + entry.firstName()
            + ", год " + entry.birthYear() + ", команда «" + entry.team() + "»)")
        .reduce((first, second) -> first + "; " + second)
        .orElse("");
    return "Участник " + query.describe() + " совпал с несколькими записями листа рейтинга, id не присвоен: "
        + foundEntries;
  }

  private enum Criterion {
    LAST_NAME,
    FIRST_NAME,
    BIRTH_YEAR,
    TEAM
  }

  /**
   * Данные участника протокола, по которым ведётся поиск.
   */
  private record Query(String lastName, String firstName, Integer birthYear, String team, Gender gender) {

    boolean matches(RatingEntry entry, Set<Criterion> criteria) {
      return (!criteria.contains(Criterion.LAST_NAME) || equalsIgnoreCase(entry.lastName(), lastName))
          && (!criteria.contains(Criterion.FIRST_NAME) || equalsIgnoreCase(entry.firstName(), firstName))
          && (!criteria.contains(Criterion.BIRTH_YEAR) || Objects.equals(entry.birthYear(), birthYear))
          && (!criteria.contains(Criterion.TEAM) || equalsIgnoreCase(entry.team(), team));
    }

    private static boolean equalsIgnoreCase(String actual, String expected) {
      return actual != null && expected != null
          ? actual.equalsIgnoreCase(expected)
          : Objects.equals(actual, expected);
    }

    String describe() {
      return lastName + " " + firstName + " (пол " + gender + ", год " + birthYear + ", команда «" + team + "»)";
    }
  }
}
