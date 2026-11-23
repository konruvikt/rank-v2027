package ru.fsork.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ru.fsork.dto.WindowRank;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RatingWindowCalculatorTest {

  private static final String P1 = "p1";
  private static final String P2 = "p2";

  // Окно из трёх стартов, минимальный коэффициент 0,5, доля лучших 0,5.
  // Коэффициенты по позициям: 1; 0,75; 0,5 (шаг (1 − 0,5) / 2 = 0,25).
  private final RatingWindowCalculator threeStarts = calculator(3);

  // Окно из пяти стартов: коэффициенты 1; 0,875; 0,75; 0,625; 0,5 (шаг 0,125).
  private final RatingWindowCalculator fiveStarts = calculator(5);

  // Окно из десяти стартов (как в application.yml): шаг 0,5 / 9 ≈ 0,0556.
  private final RatingWindowCalculator tenStarts = calculator(10);

  private static RatingWindowCalculator calculator(int size) {
    return new RatingWindowCalculator(size, new BigDecimal("0.5"), new BigDecimal("0.5"));
  }

  // Коэффициент самого свежего старта (позиция 0) равен 1.0, самого старого в окне (позиция size − 1) — 0.5.
  @Test
  void newestStartHasCoefficientOneAndOldestInWindowHasMinimum() {
    assertEquals(0, BigDecimal.ONE.compareTo(tenStarts.coefficientOf(0)));
    assertEquals(0, new BigDecimal("0.5").compareTo(tenStarts.coefficientOf(9)));
  }

  // Коэффициенты убывают линейно: позиция 1 в окне из 10 стартов → 1 − 0,5 × 1 / 9 = 0,9444…
  @Test
  void coefficientsDecreaseLinearlyBetweenNewestAndOldest() {
    assertEquals(0, new BigDecimal("0.9444444444").compareTo(tenStarts.coefficientOf(1).setScale(10, java.math.RoundingMode.HALF_UP)));
    assertEquals(0, new BigDecimal("0.75").compareTo(threeStarts.coefficientOf(1)));
    assertEquals(0, new BigDecimal("0.875").compareTo(fiveStarts.coefficientOf(1)));
  }

  // Доля лучших 0,5 округляется вверх: 5 стартов → 2,5 → 3 лучших; 1 старт → 0,5 → 1; 3 старта → 1,5 → 2; 10 → 5.
  @Test
  void topCountRoundsUp() {
    assertEquals(3, tenStarts.topCount(5));
    assertEquals(1, tenStarts.topCount(1));
    assertEquals(2, tenStarts.topCount(3));
    assertEquals(5, tenStarts.topCount(10));
  }

  // Окно из десяти стартов с минимальным коэффициентом 0,91 (как в application.yml): шаг (1 − 0,91) / 9 = 0,01.
  // Позиция 1 → 0,99; позиция 9 (самый старый в окне) → 0,91.
  @Test
  void configuredWindowDecaysFromOneToNinetyOnePercent() {
    RatingWindowCalculator configured = new RatingWindowCalculator(10, new BigDecimal("0.91"), new BigDecimal("0.5"));

    assertEquals(0, new BigDecimal("0.99").compareTo(configured.coefficientOf(1)));
    assertEquals(0, new BigDecimal("0.91").compareTo(configured.coefficientOf(9)));
  }

  // Ri и коэффициент по всем позициям окна (от свежего к старому), пропуск старта даёт Ri 0.
  // Позиция 0 — пропуск → 0; позиция 1 — Ri 80 × 0,75 = 60,00; позиция 2 — Ri 100 × 0,5 = 50,00.
  @Test
  void weightedRanksKeepEveryWindowPositionWithZeroForMissedStart() {
    List<Map<String, BigDecimal>> starts = List.of(
        Map.of(),
        Map.of(P1, new BigDecimal("80")),
        Map.of(P1, new BigDecimal("100")));

    assertEquals(List.of("0.00", "60.00", "50.00"),
        formattedWeightedRanks(threeStarts.windowRanksOf(P1, starts)));
  }

  // Окно из трёх стартов: в списке только три позиции, даже если истории больше.
  @Test
  void weightedRanksAreLimitedToWindowSize() {
    List<Map<String, BigDecimal>> starts = List.of(
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")));

    assertEquals(3, threeStarts.windowRanksOf(P1, starts).size());
  }

  private static List<String> formattedWeightedRanks(List<WindowRank> values) {
    return values.stream().map(WindowRank::weighted)
        .map(value -> value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString())
        .toList();
  }

  // Один старт (текущий, без истории): n = 1, значение = Ri × 1 = 80 → ТР = 80,00.
  @Test
  void singleStartGivesItsOwnValue() {
    assertEquals(0, new BigDecimal("80.00").compareTo(ratingOf(threeStarts, P1, List.of(Map.of(P1, new BigDecimal("80"))))));
  }

  // Три старта с Ri = 100 (текущий и два предыдущих): взвешенные значения 100; 75; 50.
  // n = ceil(1,5) = 2 → лучшие 100 и 75 → (100 + 75) / 2 = 87,50.
  @Test
  void equalRiAcrossWindowIsWeightedByCoefficients() {
    List<Map<String, BigDecimal>> starts = List.of(
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")));

    assertEquals(0, new BigDecimal("87.50").compareTo(ratingOf(threeStarts, P1, starts)));
  }

  // Текущий старт — пропуск (Ri = 0). Предыдущие: 100 (коэф. 0,75) и 100 (коэф. 0,5).
  // Взвешенные: 0; 75; 50. n = 2 → лучшие 75 и 50 → (75 + 50) / 2 = 62,50.
  @Test
  void missedCurrentStartCountsAsZeroAndDropsOutOfTopCount() {
    List<Map<String, BigDecimal>> starts = List.of(
        Map.of(),
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")));

    assertEquals(0, new BigDecimal("62.50").compareTo(ratingOf(threeStarts, P1, starts)));
  }

  // Пять стартов с Ri = 100: коэффициенты 1; 0,875; 0,75; 0,625; 0,5 → значения 100; 87,5; 75; 62,5; 50.
  // n = ceil(2,5) = 3 → лучшие 100; 87,5; 75 → сумма 262,5 / 3 = 87,50.
  @Test
  void fiveStartsUseThreeBestWithLinearCoefficients() {
    List<Map<String, BigDecimal>> starts = List.of(
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")));

    assertEquals(0, new BigDecimal("87.50").compareTo(ratingOf(fiveStarts, P1, starts)));
  }

  // Окно из трёх стартов: четвёртый (самый старый) старт с Ri = 1000 выходит из окна и не учитывается.
  // Учитываются три старта по 100: n = 2 → (100 + 75) / 2 = 87,50.
  @Test
  void startsOutsideWindowAreIgnored() {
    List<Map<String, BigDecimal>> starts = List.of(
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("100")),
        Map.of(P1, new BigDecimal("1000")));

    assertEquals(0, new BigDecimal("87.50").compareTo(ratingOf(threeStarts, P1, starts)));
  }

  // Участник, которого нет ни в одном старте окна, получает ТР = 0,00.
  @Test
  void participantAbsentFromAllStartsGetsZero() {
    List<Map<String, BigDecimal>> starts = List.of(Map.of(P2, new BigDecimal("50")));

    assertEquals(0, BigDecimal.ZERO.compareTo(ratingOf(threeStarts, P1, starts)));
  }

  // Каждый участник считается независимо: p1 = 100, p2 = 60 (один старт, n = 1).
  @Test
  void eachParticipantIsCalculatedIndependently() {
    List<Map<String, BigDecimal>> starts = List.of(Map.of(P1, new BigDecimal("100"), P2, new BigDecimal("60")));

    Map<String, BigDecimal> ratings = threeStarts.ratingsOf(Set.of(P1, P2), starts);

    assertEquals(0, new BigDecimal("100.00").compareTo(ratings.get(P1)));
    assertEquals(0, new BigDecimal("60.00").compareTo(ratings.get(P2)));
  }

  // Пустой список стартов: нечего рассчитывать, нужна понятная ошибка.
  @Test
  void emptyStartsAreRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> threeStarts.ratingsOf(Set.of(P1), List.of()));
  }

  // Некорректные параметры окна отклоняются при создании калькулятора.
  @Test
  void invalidParametersAreRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> new RatingWindowCalculator(0, new BigDecimal("0.5"), new BigDecimal("0.5")));
    assertThrows(IllegalArgumentException.class,
        () -> new RatingWindowCalculator(3, BigDecimal.ZERO, new BigDecimal("0.5")));
    assertThrows(IllegalArgumentException.class,
        () -> new RatingWindowCalculator(3, new BigDecimal("0.5"), new BigDecimal("1.5")));
  }

  private static BigDecimal ratingOf(RatingWindowCalculator calculator, String id, List<Map<String, BigDecimal>> starts) {
    return calculator.ratingsOf(Set.of(id), starts).get(id);
  }
}
