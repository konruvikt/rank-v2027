package ru.fsork.dto;

import java.math.BigDecimal;

/**
 * Возрастная группа без учёта пола. Задаёт ранг по умолчанию для Rсор (таблица «Ранг возрастной группы», README 4.1)
 * и порог среднего балла разрядов группы (README 4.3): если средний балл не ниже порога, расчётный Rсор заменяется
 * рангом по умолчанию.
 */
public enum AgeGroup {
  AGE_10(10, 10, 4),
  AGE_12(12, 25, 20),
  AGE_14(14, 40, 30),
  AGE_16(16, 55, 40),
  AGE_18(18, 65, 50),
  AGE_20(20, 75, 60),
  AGE_21(21, 85, 70),
  AGE_21A(21, 75, 55),
  AGE_35(35, 75, 50),
  AGE_40(40, 70, 45),
  AGE_45(45, 65, 40),
  AGE_50(50, 60, 35),
  AGE_55(55, 55, 30),
  AGE_60(60, 45, 25),
  AGE_65(65, 35, 20),
  AGE_70(70, 25, 15),
  AGE_75(75, 17, 10),
  AGE_80(80, 10, 5);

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

  /**
   * Обозначение группы без пола в протоколах: «21А» (кириллическая А), «10», «80».
   */
  public String label() {
    return name().substring("AGE_".length()).replace('A', 'А');
  }
}