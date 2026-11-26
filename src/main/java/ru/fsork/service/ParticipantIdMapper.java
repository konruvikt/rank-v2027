package ru.fsork.service;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Logger;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSheets;

/**
 * Сопоставление участника протокола с участником текущего ранга.
 * Пол выбирает лист ранга, поэтому в поиске участвуют только записи того же пола. Поиск идёт по этапам, первый найденный результат выигрывает:
 * <ol>
 *   <li>пол, фамилия, имя, год рождения (команда не учитывается);</li>
 *   <li>пол и три параметра из фамилии, имени, года рождения и команды; на этом этапе пропускается один из них.</li>
 * </ol>
 * Если на этапе найдено больше одной записи, берём запись с наибольшим текущим рангом (при равенстве — первую в листе),
 * логируем все совпадения и не создаём новый id.
 */
class ParticipantIdMapper {

  private static final Logger LOG = Logger.getLogger(ParticipantIdMapper.class.getName());

  private static final List<Set<Criterion>> SEARCH_STAGES = List.of(
      Set.of(Criterion.LAST_NAME, Criterion.FIRST_NAME, Criterion.BIRTH_YEAR),
      Set.of(Criterion.LAST_NAME, Criterion.BIRTH_YEAR, Criterion.TEAM),
      Set.of(Criterion.FIRST_NAME, Criterion.BIRTH_YEAR, Criterion.TEAM),
      Set.of(Criterion.LAST_NAME, Criterion.FIRST_NAME, Criterion.TEAM));

  /**
   * Ищет id участника в листе ранга.
   *
   * @param lastName    фамилия из протокола
   * @param firstName   имя из протокола, может быть пустым
   * @param birthYear   год рождения, может быть null, если в протоколе его нет
   * @param team        команда из протокола, пустая строка, если её нет
   * @param gender      пол участника, по нему выбирается лист ранга
   * @param ratingSheets ранг того же зачёта
   * @return id найденного участника, или null, если участник не найден
   */
  String findParticipantId(String lastName, String firstName, Integer birthYear, String team, Gender gender,
      RatingSheets ratingSheets) {
    return findParticipantIds(
        List.of(new Query(lastName, firstName, birthYear, team, gender)), ratingSheets).getFirst();
  }

  /**
   * Ищет id сразу для всех участников протокола. Этапы идут по очереди для всех участников: сначала точные совпадения,
   * затем более слабые. Запись листа, уже присвоенная другому участнику, повторно не выдаётся, поэтому слабый критерий
   * не может забрать id у участника, найденного по полному совпадению.
   *
   * @param queries      участники протокола в порядке протокола
   * @param ratingSheets ранг того же зачёта
   * @return id в том же порядке, что и queries; null там, где участник не найден
   */
  List<String> findParticipantIds(List<Query> queries, RatingSheets ratingSheets) {
    Objects.requireNonNull(ratingSheets, "Ранг зачёта не указан");
    String[] ids = new String[queries.size()];
    boolean[] resolved = new boolean[queries.size()];
    Set<String> takenIds = new HashSet<>();
    for (Set<Criterion> criteria : SEARCH_STAGES) {
      for (int index = 0; index < queries.size(); index++) {
        if (resolved[index]) {
          continue;
        }
        Query query = queries.get(index);
        List<RatingEntry> found = ratingSheets.sheetOf(query.gender()).entries().stream()
            .filter(entry -> !takenIds.contains(entry.participantId()))
            .filter(entry -> query.matches(entry, criteria))
            .toList();
        if (found.isEmpty()) {
          continue;
        }
        RatingEntry chosen = found.stream().max(Comparator.comparing(RatingEntry::currentRank)).orElseThrow();
        if (found.size() > 1) {
          LOG.warning(ambiguityMessage(query, chosen, found));
        }
        ids[index] = chosen.participantId();
        takenIds.add(ids[index]);
        resolved[index] = true;
      }
    }
    return Arrays.asList(ids);
  }

  private static String ambiguityMessage(Query query, RatingEntry chosen, List<RatingEntry> found) {
    String candidates = found.stream()
        .map(entry -> "id «" + entry.participantId() + "» (" + entry.lastName() + " " + entry.firstName()
            + ", год " + entry.birthYear() + ", команда «" + entry.team() + "», текущий ранг " + entry.currentRank() + ")")
        .reduce((first, second) -> first + "; " + second)
        .orElse("");
    return "Участник " + query.describe() + " похож сразу на несколько участников прошлого ранга. "
        + "Выбрана запись id «" + chosen.participantId() + "» с наибольшим текущим рангом " + chosen.currentRank()
        + ", новый id не создан. Все совпадения: " + candidates + ". Проверьте участника вручную.";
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
  record Query(String lastName, String firstName, Integer birthYear, String team, Gender gender) {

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
      String sex = gender == Gender.MALE ? "мужчина" : "женщина";
      return lastName + " " + firstName + " (" + sex + ", " + birthYear + " г.р., команда «" + team + "»)";
    }
  }
}
