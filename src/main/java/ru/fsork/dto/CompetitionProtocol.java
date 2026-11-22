package ru.fsork.dto;

import java.util.List;
import java.util.Objects;

/**
 * Протокол соревнования: само соревнование, результаты всех его групп и сообщения о проигнорированных результатах.
 */
public record CompetitionProtocol(Competition competition, List<GroupResults> groupResults,
    List<String> ignoredResults) {

  public CompetitionProtocol {
    Objects.requireNonNull(competition, "Соревнование в протоколе не указано");
    Objects.requireNonNull(groupResults, "Группы протокола не указаны");
    Objects.requireNonNull(ignoredResults, "Список проигнорированных результатов не указан");
    groupResults = List.copyOf(groupResults);
    ignoredResults = List.copyOf(ignoredResults);
  }

  public CompetitionProtocol(Competition competition, List<GroupResults> groupResults) {
    this(competition, groupResults, List.of());
  }
}
