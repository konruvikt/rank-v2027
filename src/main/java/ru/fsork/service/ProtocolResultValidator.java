package ru.fsork.service;

import java.time.Duration;
import java.util.Optional;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.ParticipantResult;

/**
 * Проверки результата участника при разборе протокола. Результат, который не проходит проверку, не учитывается.
 * <ul>
 *   <li>Время финиша больше трёх часов считается ошибкой протокола.</li>
 *   <li>Год рождения из протокола должен соответствовать возрастной группе с допуском ±1 год (см. {@link AgeGroupValidator}).</li>
 * </ul>
 */
class ProtocolResultValidator {

  static final Duration MAX_TIME = Duration.ofHours(3);

  private final AgeGroupValidator ageGroupValidator = new AgeGroupValidator();

  boolean isSlow(ParticipantResult result) {
    return result.time() != null && result.time().compareTo(MAX_TIME) > 0;
  }

  /**
   * Проверяет год рождения участника по возрастной группе.
   *
   * @return сообщение о проигнорированном результате, или пусто, если год рождения соответствует группе или не распознан
   */
  Optional<String> ageGroupViolation(String fileName, AgeGenderGroup group, ParticipantResult result, int competitionYear) {
    try {
      ageGroupValidator.validate(result.lastName() + " " + result.firstName(), group, result.birthYear(),
          competitionYear);
      return Optional.empty();
    } catch (IllegalArgumentException e) {
      return Optional.of("Протокол «" + fileName + "»: результат проигнорирован. " + e.getMessage());
    }
  }
}
