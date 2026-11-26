package ru.fsork.dto;

import java.math.BigDecimal;

/**
 * Возрастная группа без учёта пола. Задаёт ранг по умолчанию для Rсор (таблица «Ранг возрастной группы», README 4.1)
 * и порог среднего балла разрядов группы (README 4.3): если средний балл не ниже порога, расчётный Rсор заменяется
 * рангом по умолчанию.
 */
public enum AgeGroup {
  AGE_10(10, 10, 5),
  AGE_12(12, 25, 22),
  AGE_14(14, 40, 30),
  AGE_16(16, 55, 42),
  AGE_18(18, 65, 52),
  AGE_20(20, 75, 60),
  AGE_21(21, 85, 65),
  AGE_21A(21, 75, 58),
  AGE_35(35, 75, 40),
  AGE_40(40, 70, 36),
  AGE_45(45, 65, 30),
  AGE_50(50, 60, 26),
  AGE_55(55, 55, 22),
  AGE_60(60, 45, 18),
  AGE_65(65, 35, 15),
  AGE_70(70, 25, 12),
  AGE_75(75, 17, 10),
  AGE_80(80, 10, 8);

  private final int age;
  private final BigDecimal defaultRank;
  private final int sportRankAverageThreshold;

  AgeGroup(int age, int defaultRank, int sportRankAverageThreshold) {
    this.age = age;
    this.defaultRank = BigDecimal.valueOf(defaultRank);
    this.sportRankAverageThreshold = sportRankAverageThreshold;
  }

  public int age() {
    return age;
  }

  public BigDecimal defaultRank() {
    return defaultRank;
  }

  public int sportRankAverageThreshold() {
    return sportRankAverageThreshold;
  }
}