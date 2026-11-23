package ru.fsork.service;

import ru.fsork.dto.RatingSeries;

/**
 * Градиент столбца «Текущий ранг»: от тёмного цвета зачёта у лидера до белого у последнего места.
 * Позиция t = (место − 1) / (участников − 1) лежит в диапазоне [0; 1]; при одном участнике t = 0.
 */
final class RankGradient {

  private static final double WHITE_TEXT_LIMIT = 0.5;
  private static final int WHITE_CHANNEL = 255;

  private RankGradient() {
  }

  static double positionOf(int place, int participants) {
    return participants <= 1 ? 0 : (place - 1) / (double) (participants - 1);
  }

  /**
   * Цвет фона в формате RGB: каждый канал интерполируется между цветом лидера и белым.
   */
  static int[] backgroundRgb(RatingSeries series, double position) {
    int[] leader = leaderRgb(series);
    int[] rgb = new int[3];
    for (int channel = 0; channel < rgb.length; channel++) {
      rgb[channel] = (int) Math.round(leader[channel] + (WHITE_CHANNEL - leader[channel]) * position);
    }
    return rgb;
  }

  /**
   * Текст белый в верхней половине градиента и чёрный, начиная с середины.
   */
  static boolean hasWhiteText(double position) {
    return position < WHITE_TEXT_LIMIT;
  }

  // Тёмные цвета лидера: зелёный для FOREST, тёмно-оранжевый для PARK, тёмно-синий для WINTER.
  private static int[] leaderRgb(RatingSeries series) {
    return switch (series) {
      case FOREST -> new int[]{0, 100, 0};
      case PARK -> new int[]{179, 71, 0};
      case WINTER -> new int[]{0, 0, 139};
    };
  }
}
