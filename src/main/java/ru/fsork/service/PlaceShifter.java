package ru.fsork.service;

import java.util.List;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;

/**
 * Пересчитывает места финишировавших участников группы после снятия участника из середины протокола:
 * все, у кого место было больше освободившегося, поднимаются на одну позицию.
 */
final class PlaceShifter {

  private PlaceShifter() {
  }

  /**
   * @param participants участники группы после снятия (у снятого место уже очищено)
   * @param removedPlace место, которое освободилось
   * @return участники, у которых место больше освободившегося, с местом на единицу меньше
   */
  static List<ParticipantResult> shiftAfterWithdrawal(List<ParticipantResult> participants, int removedPlace) {
    return participants.stream()
        .map(participant -> isBehind(participant, removedPlace) ? withPlace(participant, participant.place() - 1) : participant)
        .toList();
  }

  private static boolean isBehind(ParticipantResult participant, int removedPlace) {
    return participant.status() == ParticipantStatus.FINISHED
        && participant.place() != null
        && participant.place() > removedPlace;
  }

  private static ParticipantResult withPlace(ParticipantResult participant, int place) {
    return new ParticipantResult(participant.participantId(), participant.firstName(), participant.lastName(),
        participant.birthYear(), participant.team(), participant.sportRank(), participant.status(), place,
        participant.time());
  }
}
