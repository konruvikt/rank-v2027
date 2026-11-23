package ru.fsork.config;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.yaml.snakeyaml.Yaml;

/**
 * Параметры расчёта ранга, загружаемые из файла application.yml в ресурсах.
 */
public final class RatingConfig {

  private static final String CONFIG_FILE = "application.yml";

  private RatingConfig() {
  }

  /**
   * Размер скользящего окна в стартах из секции rating.window.size.
   *
   * @return целое число не меньше 1, например 10
   */
  public static int windowSize() {
    int size = parseInt(requiredValue("window.size", "Размер окна"), "Размер окна");
    if (size < 1) {
      throw new IllegalStateException("Размер окна в файле " + CONFIG_FILE + " должен быть не меньше 1");
    }
    return size;
  }

  /**
   * Коэффициент самого старого старта в окне из секции rating.window.min-coefficient.
   *
   * @return число больше 0 и не больше 1, например 0,5
   */
  public static BigDecimal windowMinCoefficient() {
    return fractionOf("window.min-coefficient", "Минимальный коэффициент окна");
  }

  /**
   * Доля лучших стартов из окна из секции rating.top.percent.
   *
   * @return число больше 0 и не больше 1, например 0,5
   */
  public static BigDecimal topPercent() {
    return fractionOf("top.percent", "Доля лучших стартов");
  }

  /**
   * Таблица количества лучших для t_сравнит из секции rating.comparative-time-best-count.
   *
   * @return карта «минимальное число участников → сколько лучших брать», отсортированная по ключу
   */
  public static NavigableMap<Integer, Integer> comparativeTimeBestCount() {
    return intTable("comparative-time-best-count", "Количество лучших для t_сравнит");
  }

  /**
   * Таблица количества лучших в ТР для Rсор из секции rating.competition-rank-top-count.
   *
   * @return карта «минимальное число участников → сколько лучших брать», отсортированная по ключу
   */
  public static NavigableMap<Integer, Integer> competitionRankTopCount() {
    return intTable("competition-rank-top-count", "Количество лучших в ТР для Rсор");
  }

  /**
   * Таблица «Ранг возрастной группы» из секции rating.age-group-rank.
   *
   * @return карта «ключ группы → ранг», например «21» → 85, «21A» → 70 (см. {@link ru.fsork.dto.AgeGroup#ageGroupRankKey()})
   */
  public static Map<String, BigDecimal> ageGroupRank() {
    Map<String, BigDecimal> result = new HashMap<>();
    tableSection("age-group-rank", "Ранг возрастной группы").forEach((ageKey, rank) ->
        result.put(String.valueOf(ageKey), parseDecimal(rank, "Ранг возрастной группы")));
    return Collections.unmodifiableMap(result);
  }

  private static BigDecimal fractionOf(String key, String title) {
    BigDecimal value = nonNegativeDecimal(key, title);
    if (value.signum() == 0 || value.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalStateException(
          title + " в файле " + CONFIG_FILE + " должна быть больше 0 и не больше 1");
    }
    return value;
  }

  private static NavigableMap<Integer, Integer> intTable(String key, String title) {
    NavigableMap<Integer, Integer> result = new TreeMap<>();
    tableSection(key, title).forEach((minCount, value) ->
        result.put(parseInt(minCount, title), parseInt(value, title)));
    if (result.firstKey() != 1) {
      throw new IllegalStateException(
          "Таблица «" + title + "» в файле " + CONFIG_FILE + " должна начинаться с ключа 1");
    }
    return Collections.unmodifiableNavigableMap(result);
  }

  private static Map<?, ?> tableSection(String key, String title) {
    Object value = readRatingSection().get(key);
    if (!(value instanceof Map<?, ?> table) || table.isEmpty()) {
      throw new IllegalStateException(
          "В файле " + CONFIG_FILE + " не указана таблица «" + title + "» (rating." + key + ")");
    }
    return table;
  }

  private static int parseInt(Object value, String title) {
    try {
      return Integer.parseInt(value.toString());
    } catch (NumberFormatException e) {
      throw new IllegalStateException(
          title + " в файле " + CONFIG_FILE + " должно быть целым числом, а не «" + value + "»", e);
    }
  }

  private static BigDecimal parseDecimal(Object value, String title) {
    try {
      return new BigDecimal(value.toString());
    } catch (NumberFormatException e) {
      throw new IllegalStateException(
          title + " в файле " + CONFIG_FILE + " должно быть числом, а не «" + value + "»", e);
    }
  }

  private static BigDecimal nonNegativeDecimal(String key, String title) {
    BigDecimal number = parseDecimal(requiredValue(key, title), title);
    if (number.signum() < 0) {
      throw new IllegalStateException(title + " в файле " + CONFIG_FILE + " не может быть отрицательным");
    }
    return number;
  }

  /**
   * Значение параметра по пути через точки внутри секции rating, например «window.size».
   */
  private static Object requiredValue(String dottedKey, String title) {
    Object current = readRatingSection();
    for (String part : dottedKey.split("\\.")) {
      if (!(current instanceof Map<?, ?> map)) {
        current = null;
        break;
      }
      current = map.get(part);
    }
    if (current == null) {
      throw new IllegalStateException(
          "В файле " + CONFIG_FILE + " не указан параметр «" + title + "» (rating." + dottedKey + ")");
    }
    return current;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> readRatingSection() {
    try (InputStream input = RatingConfig.class.getClassLoader().getResourceAsStream(CONFIG_FILE)) {
      if (input == null) {
        throw new IllegalStateException("Файл конфигурации " + CONFIG_FILE + " не найден в ресурсах");
      }
      Object root = new Yaml().load(input);
      if (!(root instanceof Map<?, ?> rootMap) || !(rootMap.get("rating") instanceof Map<?, ?> rating)) {
        throw new IllegalStateException("В файле " + CONFIG_FILE + " отсутствует секция rating");
      }
      return (Map<String, Object>) rating;
    } catch (IOException e) {
      throw new IllegalStateException("Не удалось прочитать файл конфигурации " + CONFIG_FILE, e);
    }
  }
}
