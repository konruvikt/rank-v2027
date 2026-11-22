package ru.fsork.service;

import java.util.Optional;

/**
 * Сопоставление участника протокола с участником текущего рейтинга по фамилии, имени и году рождения.
 */
class ParticipantIdMapper {

  /**
   * Ищет id участника в рейтинге.
   *
   * @param lastName  фамилия из протокола
   * @param firstName имя из протокола, может быть пустым
   * @param birthYear год рождения, может быть null, если в протоколе его нет
   * @return id найденного участника или пустой Optional для нового участника
   */
  Optional<String> findParticipantId(String lastName, String firstName, Integer birthYear) {
    return Optional.empty();
  }
}
