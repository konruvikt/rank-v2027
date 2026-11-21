package ru.fsork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class RatingConfigTest {

  // Штраф β читается из rating.skip-or-dnf-penalty в rating.yml.
  @Test
  void skipOrDnfPenaltyIsReadFromConfig() {
    assertEquals(0, new BigDecimal("0.02").compareTo(RatingConfig.skipOrDnfPenalty()));
  }
}
