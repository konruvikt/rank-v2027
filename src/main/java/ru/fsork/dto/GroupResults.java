package ru.fsork.dto;

import java.util.List;
import java.util.Objects;

/**
 * Результаты одной возрастной группы соревнования.
 */
public record GroupResults(AgeGenderGroup group, List<ParticipantResult> participants) {

  public GroupResults {
    Objects.requireNonNull(group, "Возрастная группа не указана");
    Objects.requireNonNull(participants, "Список участников группы не указан");
    participants = List.copyOf(participants);
  }
}
