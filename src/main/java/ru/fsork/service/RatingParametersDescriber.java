package ru.fsork.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.NavigableMap;
import java.util.stream.Collectors;
import ru.fsork.config.RatingConfig;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.RatingParameter;
import ru.fsork.dto.StartType;

/**
 * Общие для всех групп параметры соревнования, которые пишутся на лист «Метаданные»: формулы расчёта и коэффициенты,
 * применённые в данном соревновании. Данные, различающиеся по группам, сюда не входят.
 */
public final class RatingParametersDescriber {

  private RatingParametersDescriber() {
  }

  /**
   * Параметры соревнования в фиксированном порядке.
   *
   * @param level          уровень (статус) соревнования
   * @param startType      тип старта, от которого зависит k
   * @param startsInWindow число стартов, вошедших в окно текущего зачёта (включая текущий); из них в зачёт идёт доля
   *                       rating.top.percent
   * @return пары «название — значение» для листа «Метаданные»
   */
  public static List<RatingParameter> describe(CompetitionLevel level, StartType startType, int startsInWindow) {
    return List.of(
        new RatingParameter("Формула текущего ранга (ТР)",
            "Среднее рангов участника (Ri) среди стартов-в-зачёт в рамках окна с приведением лидера к 100"),
        new RatingParameter("Размер окна", String.valueOf(RatingConfig.windowSize())),
        new RatingParameter("Количество стартов-в-зачёт",
            String.valueOf(RatingWindowCalculator.fromConfig().topCount(startsInWindow))),
        new RatingParameter("Ранг соревнования участника (Ri)",
            "Ri = (t_сравнит / t_участника) × Rсор × (1 − k × ((S − 1) / (N − 1)))"),
        new RatingParameter("max(t_сравнит / t_участника)", plain(RatingConfig.timeRatioMax())),
        new RatingParameter("Доля лучших для t_сравнит", plain(RatingConfig.comparativeTimeBestShare())
            + " (максимум " + RatingConfig.comparativeTimeMaxTopCount() + ")"),
        new RatingParameter("Формула ранга соревнования (Rсор)",
            "max(средний ТР лучших участников группы; ранг возрастной группы из таблицы) × коэффициент статуса"),
        new RatingParameter("Лучших участников для Rсор",
            topCountTable(RatingConfig.competitionRankTopCountByParticipants())),
        new RatingParameter("Коэффициент статуса соревнования", plain(level.statusCoefficient())),
        new RatingParameter("Коэффициент типа старта k", plain(startType.coefficient())),

      new RatingParameter("S", "место участника"),
      new RatingParameter("N", "общее количество участников группы (без снятых и не стартовавших)"));
  }

  private static String topCountTable(NavigableMap<Integer, Integer> table) {
    return table.entrySet().stream()
        .map(row -> "от " + row.getKey() + " участников — " + row.getValue())
        .collect(Collectors.joining("; "));
  }

  private static String plain(BigDecimal value) {
    return value.toPlainString();
  }
}
