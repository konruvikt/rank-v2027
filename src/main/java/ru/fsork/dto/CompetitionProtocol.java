package ru.fsork.dto;

import java.util.List;
import java.util.Objects;

/**
 * Протокол соревнования: само соревнование и результаты всех его групп.
 */
public record CompetitionProtocol(Competition competition, List<GroupResults> groupResults) {

  public CompetitionProtocol {
    Objects.requireNonNull(competition, "Соревнование в протоколе не указано");
    Objects.requireNonNull(groupResults, "Группы протокола не указаны");
    groupResults = List.copyOf(groupResults);
  }
}
