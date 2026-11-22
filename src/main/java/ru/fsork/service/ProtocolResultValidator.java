package ru.fsork.service;

import java.time.Duration;
import java.util.logging.Logger;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.ParticipantResult;

/**
 * Проверки результата участника при разборе протокола. Результат, который не проходит проверку, не учитывается.
 * <ul>
 *   <li>Время финиша больше трёх часов считается ошибкой протокола.</li>
 *   <li>Год рождения из протокола должен соответствовать возрастной группе (см. {@link AgeGroupValidator}).</li>
 * </ul>
 */
class ProtocolResultValidator {

  private static final Logger LOG = Logger.getLogger(ProtocolResultValidator.class.getName());

  static final Duration MAX_TIME = Duration.ofHours(3);

  private final AgeGroupValidator ageGroupValidator = new AgeGroupValidator();

  boolean isSlow(ParticipantResult result) {
    return result.time() != null && result.time().compareTo(MAX_TIME) > 0;
  }

  /**
   * Проверяет год рождения участника по возрастной группе. Несоответствие записывается в лог как игнорируемый результат.
   *
   * @return true, если год рождения соответствует группе или не распознан
   */
  boolean fitsAgeGroup(String fileName, AgeGroup group, ParticipantResult result, int competitionYear) {
    try {
      ageGroupValidator.validate(result.lastName() + " " + result.firstName(), group, result.birthYear(),
          competitionYear);
      return true;
    } catch (IllegalArgumentException e) {
      LOG.warning("Протокол «" + fileName + "»: результат проигнорирован. " + e.getMessage());
      return false;
    }
  }
}
