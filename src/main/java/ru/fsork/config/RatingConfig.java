package ru.fsork.config;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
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

  /**
   * Доля лучших участников группы для t_сравнит из секции rating.comparative-time.best-share.
   *
   * @return число больше 0 и не больше 1, например 0.67 (≈ 2/3)
   */
  public static BigDecimal comparativeTimeBestShare() {
    return fractionOf("comparative-time.best-share", "Доля лучших для t_сравнит");
  }

  /**
   * Максимальное число лучших участников для t_сравнит из секции rating.comparative-time.max-top-count.
   *
   * @return целое число не меньше 1, например 5
   */
  public static int comparativeTimeMaxTopCount() {
    int count = parseInt(requiredValue("comparative-time.max-top-count", "Максимум лучших для t_сравнит"),
        "Максимум лучших для t_сравнит");
    if (count < 1) {
      throw new IllegalStateException(
          "Максимум лучших для t_сравнит в файле " + CONFIG_FILE + " должен быть не меньше 1");
    }
    return count;
  }

  /**
   * Максимум первого множителя t_сравнит / t_участника из секции rating.time-ratio.max.
   *
   * @return число не меньше 1, например 1.1
   */
  public static BigDecimal timeRatioMax() {
    BigDecimal value = parseDecimal(requiredValue("time-ratio.max", "Максимум первого множителя"),
        "Максимум первого множителя");
    if (value.compareTo(BigDecimal.ONE) < 0) {
      throw new IllegalStateException("Максимум первого множителя в файле " + CONFIG_FILE + " должен быть не меньше 1");
    }
    return value;
  }

  /**
   * Доля участников группы для Rсор из секции rating.competition-rank.top-share.
   *
   * @return число больше 0 и не больше 1, например 0.34 (≈ 1/3)
   */
  public static BigDecimal competitionRankTopShare() {
    return fractionOf("competition-rank.top-share", "Доля лучших для Rсор");
  }

  /**
   * Максимальное число лучших участников для Rсор из секции rating.competition-rank.max-top-count.
   *
   * @return целое число не меньше 1, например 5
   */
  public static int competitionRankMaxTopCount() {
    int count = parseInt(requiredValue("competition-rank.max-top-count", "Максимум лучших для Rсор"),
        "Максимум лучших для Rсор");
    if (count < 1) {
      throw new IllegalStateException("Максимум лучших для Rсор в файле " + CONFIG_FILE + " должен быть не меньше 1");
    }
    return count;
  }

  private static BigDecimal fractionOf(String key, String title) {
    BigDecimal value = nonNegativeDecimal(key, title);
    if (value.signum() == 0 || value.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalStateException(
          title + " в файле " + CONFIG_FILE + " должна быть больше 0 и не больше 1");
    }
    return value;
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
