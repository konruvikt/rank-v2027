package ru.fsork.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class StartTypeTest {

  // Раздел 3 README: k = 0,15 при раздельном старте, k = 0,30 при общем старте.
  @Test
  void coefficientDependsOnStartType() {
    assertEquals(0, new BigDecimal("0.15").compareTo(StartType.SEPARATE.coefficient()));
    assertEquals(0, new BigDecimal("0.30").compareTo(StartType.MASS.coefficient()));
  }
}
