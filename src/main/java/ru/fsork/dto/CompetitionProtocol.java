package ru.fsork.dto;

import java.util.List;
import java.util.Objects;

/**
 * Протокол соревнования: само соревнование, результаты всех его групп, сообщения о проигнорированных результатах
 * и описания применённых исправлений из файла {@code corrections.txt}.
 */
public record CompetitionProtocol(Competition competition, List<GroupResults> groupResults,
    List<String> ignoredResults, List<String> appliedCorrections) {

  public CompetitionProtocol {
    Objects.requireNonNull(competition, "Соревнование в протоколе не указано");
    Objects.requireNonNull(groupResults, "Группы протокола не указаны");
    Objects.requireNonNull(ignoredResults, "Список проигнорированных результатов не указан");
    Objects.requireNonNull(appliedCorrections, "Список применённых исправлений не указан");
    groupResults = List.copyOf(groupResults);
    ignoredResults = List.copyOf(ignoredResults);
    appliedCorrections = List.copyOf(appliedCorrections);
  }

  public CompetitionProtocol(Competition competition, List<GroupResults> groupResults, List<String> ignoredResults) {
    this(competition, groupResults, ignoredResults, List.of());
  }

  public CompetitionProtocol(Competition competition, List<GroupResults> groupResults) {
    this(competition, groupResults, List.of());
  }
}
