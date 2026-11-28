package ru.fsork.service;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.NavigableMap;
import java.util.stream.IntStream;
import ru.fsork.config.RatingConfig;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.RatingMetadata;
import ru.fsork.dto.RatingParameter;
import ru.fsork.dto.RatingTable;
import ru.fsork.dto.SportRank;
import ru.fsork.dto.StartType;

/**
 * Общие для всех групп параметры соревнования, которые пишутся на лист «Метаданные»: формулы расчёта, коэффициенты,
 * применённые в данном соревновании, и таблицы из конфигурации и энамов. Данные, различающиеся по группам, сюда не входят.
 */
public final class RatingParametersDescriber {

  private static final int MIN_PARTICIPANTS = 2;

  private RatingParametersDescriber() {
  }

  /**
   * Параметры и таблицы соревнования: сначала все параметры в фиксированном порядке, затем таблицы.
   *
   * @param level          уровень (статус) соревнования
   * @param startType      тип старта, от которого зависит k
   * @param startsInWindow число стартов, вошедших в окно текущего зачёта (включая текущий); из них в зачёт идёт доля
   *                       rating.top.percent
   * @return блоки «название — значение» и таблицы для листа «Метаданные»
   */
  public static List<RatingMetadata> describe(CompetitionLevel level, StartType startType, int startsInWindow) {
    return List.of(
        new RatingParameter("Формула текущего ранга (ТР)",
            "Среднее рангов соревнования участника (Ri) среди стартов-в-зачёт в рамках окна с приведением лидера к 100"),
        new RatingParameter("Размер окна", String.valueOf(RatingConfig.windowSize())),
        new RatingParameter("Количество стартов-в-зачёт",
            String.valueOf(RatingWindowCalculator.fromConfig().topCount(startsInWindow))),
        new RatingParameter("Ранг соревнования участника (Ri)",
            "Ri = (t_сравнит / t_участника) × Rсор × (1 − k × ((S − 1) / (N − 1)))"),
        new RatingParameter("max(t_сравнит / t_участника)", plain(RatingConfig.timeRatioMax())),
        new RatingParameter("Формула ранга соревнования (Rсор)",
            "max из (средний ТР лучших участников группы ИЛИ ранг по умолчанию при достижении группой порога среднего разряда) × коэффициент статуса"),
        new RatingParameter("Коэффициент статуса соревнования", plain(level.statusCoefficient())),
        new RatingParameter("Коэффициент типа старта k", plain(startType.coefficient())),
        new RatingParameter("S", "место участника"),
        new RatingParameter("N", "количество участников с результатом (без снятых и не стартовавших)"),
        topCountTable("Участников с результатом (без снятых)", "Лучших для t_сравнит",
            RatingConfig.comparativeTimeTopCountByParticipants()),
        topCountTable("Стартовавших участников (с результатом и снятых)", "Лучших для Rсор",
            RatingConfig.competitionRankTopCountByParticipants()),
        levelTable(),
        ageGroupTable(),
        sportRankTable());
  }

  /**
   * Строки таблицы от двух участников до последнего ключа из конфига: значение, действующее при данном числе
   * участников, берётся по ближайшему меньшему ключу. Последнее число участников подписано «и более»: дальше значение
   * не меняется.
   */
  private static RatingTable topCountTable(String countHeader, String topHeader, NavigableMap<Integer, Integer> topCounts) {
    int lastParticipants = topCounts.lastKey();
    List<List<String>> rows = IntStream.rangeClosed(MIN_PARTICIPANTS, lastParticipants)
        .mapToObj(participants -> List.of(
            participantsLabel(participants, lastParticipants),
            String.valueOf(topCounts.floorEntry(participants).getValue())))
        .toList();
    return new RatingTable(List.of(countHeader, topHeader), rows);
  }

  private static String participantsLabel(int participants, int lastParticipants) {
    return participants == lastParticipants ? participants + " и более" : String.valueOf(participants);
  }

  private static RatingTable levelTable() {
    List<List<String>> rows = Arrays.stream(CompetitionLevel.values())
        .map(level -> List.of(
            level.russianName(),
            plain(level.statusCoefficient())))
        .toList();
    return new RatingTable(List.of("Уровни соревнования", "Коэффициент статуса"), rows);
  }

  private static RatingTable ageGroupTable() {
    List<List<String>> rows = Arrays.stream(AgeGroup.values())
        .map(group -> List.of(
            group.label(),
            plain(group.defaultRank()),
            String.valueOf(group.sportRankAverageThreshold())))
        .toList();
    return new RatingTable(List.of("Возрастные группы", "Ранг по умолчанию", "Порог среднего балла разрядов для применения ранга по умолчанию"), rows);
  }

  private static RatingTable sportRankTable() {
    List<List<String>> rows = Arrays.stream(SportRank.values())
        .map(rank -> List.of(rank.label(), String.valueOf(rank.points())))
        .toList();
    return new RatingTable(List.of("Разряды", "Баллы"), rows);
  }

  private static String plain(BigDecimal value) {
    return value.toPlainString();
  }
}
