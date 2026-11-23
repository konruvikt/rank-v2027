package ru.fsork.dto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Старт окна расчёта ранга для метаданных: название папки старта и его коэффициент затухания.
 *
 * @param name        название папки старта
 * @param coefficient коэффициент старта в окне (1,00 для текущего старта)
 */
public record WindowStart(String name, BigDecimal coefficient) {

  public WindowStart {
    Objects.requireNonNull(name, "Название старта окна не указано");
    Objects.requireNonNull(coefficient, "Коэффициент старта окна не указан");
  }
}
