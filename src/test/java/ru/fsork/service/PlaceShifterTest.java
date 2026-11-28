package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;

class PlaceShifterTest {

  private static ParticipantResult finished(String id, int place) {
    return new ParticipantResult(id, "Имя", "Фамилия", 2005, "", null, ParticipantStatus.FINISHED, place,
        Duration.ofMinutes(place));
  }

  private static ParticipantResult withoutFinish(String id, ParticipantStatus status) {
    return new ParticipantResult(id, "Имя", "Фамилия", 2005, "", null, status, null, null);
  }

  // Участники: A — место 1, B — снят (место уже очищено исправлением), C — место 3, D — место 4, E — без финиша,
  // F — место 5. Снятым было место 2: все финишировавшие с местом больше 2 поднимаются на одну позицию.
  // C: 3 → 2, D: 4 → 3, F: 5 → 4. A (место 1) и E (без места) не меняются.
  @Test
  void placesAfterRemovedPlaceMoveUpByOne() {
    List<ParticipantResult> participants = List.of(
        finished("a", 1), withoutFinish("b", ParticipantStatus.DNF), finished("c", 3),
        finished("d", 4), withoutFinish("e", ParticipantStatus.DID_NOT_START), finished("f", 5));

    List<ParticipantResult> shifted = PlaceShifter.shiftAfterWithdrawal(participants, 2);

    assertEquals(1, shifted.get(0).place());
    assertNull(shifted.get(1).place());
    assertEquals(2, shifted.get(2).place());
    assertEquals(3, shifted.get(3).place());
    assertNull(shifted.get(4).place());
    assertEquals(4, shifted.get(5).place());
  }

  // Corner case: снят последний финишировавший (место 3). Выше его мест нет, поэтому никто не сдвигается:
  // A — 1, B — 2 остаются, C без финиша.
  @Test
  void withdrawalOfLastFinisherShiftsNobody() {
    List<ParticipantResult> participants = List.of(
        finished("a", 1), finished("b", 2), withoutFinish("c", ParticipantStatus.DNF));

    List<ParticipantResult> shifted = PlaceShifter.shiftAfterWithdrawal(participants, 3);

    assertEquals(1, shifted.get(0).place());
    assertEquals(2, shifted.get(1).place());
  }

  // Время участников не меняется при сдвиге: у D время 4 мин, после сдвига место 3, время остаётся 4 мин.
  @Test
  void shiftKeepsTimeAndStatus() {
    List<ParticipantResult> participants = List.of(
        withoutFinish("b", ParticipantStatus.DNF), finished("d", 4));

    ParticipantResult shifted = PlaceShifter.shiftAfterWithdrawal(participants, 2).get(1);

    assertEquals(3, shifted.place());
    assertEquals(Duration.ofMinutes(4), shifted.time());
    assertEquals(ParticipantStatus.FINISHED, shifted.status());
  }
}
