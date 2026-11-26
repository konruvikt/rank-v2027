package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;

class ProtocolResultValidatorTest {

  private static final String FILE_NAME = "test.pdf";
  private static final int COMPETITION_YEAR = 2026;

  private final ProtocolResultValidator validator = new ProtocolResultValidator();

  // Граница 3 часа: результат 3:00:00 ещё допустим, 3:00:01 — больше трёх часов и считается ошибочным.
  @Test
  void timeOfExactlyThreeHoursIsKept() {
    assertFalse(validator.isSlow(finished(Duration.ofHours(3), 2010)));
  }

  @Test
  void timeOverThreeHoursIsSlow() {
    assertTrue(validator.isSlow(finished(Duration.ofHours(3).plusSeconds(1), 2010)));
  }

  // Участник без времени (н/с, снят) не имеет времени финиша, поэтому по времени он не отбрасывается.
  @Test
  void participantWithoutTimeIsNotSlow() {
    assertFalse(validator.isSlow(withoutTime(2010)));
  }

  // М10 в 2026: 2026 − 10 = 2016, с допуском 2015. Год 2014 (на два года старше границы) — результат игнорируется
  // с сообщением в лог; 2015 (на год старше, допуск) — результат учитывается.
  @Test
  void birthYearBeyondOneYearToleranceIsViolation() {
    assertTrue(validator.ageGroupViolation(FILE_NAME, AgeGenderGroup.M10, finished(Duration.ofMinutes(20), 2014),
        COMPETITION_YEAR).isPresent());
    assertTrue(validator.ageGroupViolation(FILE_NAME, AgeGenderGroup.M10, finished(Duration.ofMinutes(20), 2015),
        COMPETITION_YEAR).isEmpty());
  }

  // Сообщение о игнорируемом результате содержит имя файла, участника, группу и допустимый год рождения.
  @Test
  void violationMessageNamesFileParticipantAndAllowedBirthYear() {
    String message = validator.ageGroupViolation(FILE_NAME, AgeGenderGroup.M10, finished(Duration.ofMinutes(20), 2014),
        COMPETITION_YEAR).orElseThrow();

    assertTrue(message.startsWith("Протокол «test.pdf»: результат проигнорирован."), message);
    assertTrue(message.contains("Иванов Иван"), message);
    assertTrue(message.contains("2015 год рождения и младше"), message);
  }

  // Год рождения не распознан при разборе: соответствие проверить нельзя, поэтому результат учитывается.
  @Test
  void unknownBirthYearFits() {
    assertTrue(validator.ageGroupViolation(FILE_NAME, AgeGenderGroup.M10, finished(Duration.ofMinutes(20), null),
        COMPETITION_YEAR).isEmpty());
  }

  private static ParticipantResult finished(Duration time, Integer birthYear) {
    return new ParticipantResult(null, "Иван", "Иванов", birthYear, "Лидер", ParticipantStatus.FINISHED, 1, time);
  }

  private static ParticipantResult withoutTime(Integer birthYear) {
    return new ParticipantResult(null, "Иван", "Иванов", birthYear, "Лидер", ParticipantStatus.DNF, null, null);
  }
}
