package ru.fsork.config;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/**
 * Параметры расчёта рейтинга, загружаемые из файла rating.yml в ресурсах.
 */
public final class RatingConfig {

  private static final String CONFIG_FILE = "rating.yml";

  private RatingConfig() {
  }

  /**
   * Коэффициент статуса соревнований из секции rating.status-coefficient.
   *
   * @return неотрицательный коэффициент статуса, например 0,03
   */
  public static BigDecimal statusCoefficient() {
    Object value = readRatingSection().get("status-coefficient");
    if (value == null) {
      throw new IllegalStateException(
          "В файле " + CONFIG_FILE + " не указан коэффициент статуса (rating.status-coefficient)");
    }
    BigDecimal coefficient;
    try {
      coefficient = new BigDecimal(value.toString());
    } catch (NumberFormatException e) {
      throw new IllegalStateException(
          "Коэффициент статуса в файле " + CONFIG_FILE + " должен быть числом, а не «" + value + "»", e);
    }
    if (coefficient.signum() < 0) {
      throw new IllegalStateException("Коэффициент статуса в файле " + CONFIG_FILE + " не может быть отрицательным");
    }
    return coefficient;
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
