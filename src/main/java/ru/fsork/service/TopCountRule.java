package ru.fsork.service;

import java.util.Map;
import java.util.NavigableMap;

/**
 * Выбор количества лучших участников по таблице «число участников: количество лучших» из application.yml.
 */
final class TopCountRule {

  private TopCountRule() {
  }

  /**
   * Берётся строка таблицы с наибольшим числом участников, не превышающим participants. Если ни одна строка не подходит
   * (например, один участник при таблице от 2), берётся 1.
   */
  static int topCount(NavigableMap<Integer, Integer> table, int participants) {
    Map.Entry<Integer, Integer> rule = table.floorEntry(participants);
    return rule == null ? 1 : rule.getValue();
  }
}
