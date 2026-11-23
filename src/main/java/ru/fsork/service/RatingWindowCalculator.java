package ru.fsork.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import ru.fsork.config.RatingConfig;
import ru.fsork.dto.WindowRank;

/**
 * Расчёт текущего ранга (ТР) участников по скользящему окну последних стартов.
 * <p>
 * Старты окна идут от самого свежего (позиция 0, коэффициент 1.0) к самому старому (позиция size − 1,
 * коэффициент minCoefficient). Коэффициенты убывают линейно: k(p) = 1 − (1 − minCoefficient) × p / (size − 1).
 * Взвешенное значение участника в старте = Ri × k(p); если участник не стартовал, его Ri = 0.
 * Берётся ceil(topPercent × число стартов в окне) лучших взвешенных значений, ТР — их среднее арифметическое.
 */
public class RatingWindowCalculator {

  private static final int RANK_SCALE = 2;
  private static final int COEFFICIENT_SCALE = 10;

  private final int size;
  private final List<BigDecimal> coefficients;
  private final BigDecimal topPercent;

  public RatingWindowCalculator(int size, BigDecimal minCoefficient, BigDecimal topPercent) {
    if (size < 1) {
      throw new IllegalArgumentException("Размер окна должен быть не меньше 1, а задан: " + size);
    }
    this.size = size;
    this.coefficients = coefficientsOf(size, fractionOf(minCoefficient, "Минимальный коэффициент окна"));
    this.topPercent = fractionOf(topPercent, "Процент лучших стартов");
  }

  public static RatingWindowCalculator fromConfig() {
    return new RatingWindowCalculator(RatingConfig.windowSize(), RatingConfig.windowMinCoefficient(),
        RatingConfig.topPercent());
  }

  /**
   * Коэффициент старта по его позиции в окне: 1.0 для самого свежего, minCoefficient для самого старого.
   */
  public BigDecimal coefficientOf(int position) {
    return coefficients.get(position);
  }

  /**
   * Количество зачётных стартов: ceil(topPercent × число стартов в окне), но не меньше одного.
   */
  public int topCount(int startsInWindow) {
    int count = BigDecimal.valueOf(startsInWindow).multiply(topPercent)
        .setScale(0, RoundingMode.CEILING)
        .intValueExact();
    return Math.max(1, count);
  }

  /**
   * ТР участников по стартам окна.
   *
   * @param participantIds   id участников, для которых считается ТР
   * @param startsNewestFirst Ri участников по каждому старту: первый элемент — самый свежий старт
   * @return ТР по id участника (два знака после запятой)
   */
  public Map<String, BigDecimal> ratingsOf(Set<String> participantIds,
      List<Map<String, BigDecimal>> startsNewestFirst) {
    Objects.requireNonNull(participantIds, "Список участников не указан");
    Objects.requireNonNull(startsNewestFirst, "Список стартов не указан");
    if (startsNewestFirst.isEmpty()) {
      throw new IllegalArgumentException("Для расчёта ТР нужен хотя бы один старт");
    }
    List<Map<String, BigDecimal>> window = startsNewestFirst.subList(0, Math.min(size, startsNewestFirst.size()));
    int top = topCount(window.size());
    return participantIds.stream()
        .collect(Collectors.toMap(id -> id, id -> ratingOf(id, window, top), (first, second) -> first,
            LinkedHashMap::new));
  }

  private BigDecimal ratingOf(String participantId, List<Map<String, BigDecimal>> window, int top) {
    BigDecimal sum = windowRanksOf(participantId, window).stream()
        .map(WindowRank::weighted)
        .sorted(Comparator.reverseOrder())
        .limit(top)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    return sum.divide(BigDecimal.valueOf(top), RANK_SCALE, RoundingMode.HALF_UP);
  }

  /**
   * Ri участника по позициям окна от самого свежего старта к самому старому вместе с коэффициентами k(p).
   * Пропущенный старт даёт Ri = 0, поэтому список всегда имеет длину окна (или меньше, если историй не хватает).
   *
   * @param participantId     id участника
   * @param startsNewestFirst Ri участников по каждому старту: первый элемент — самый свежий старт
   * @return Ri и коэффициент по позициям окна
   */
  public List<WindowRank> windowRanksOf(String participantId, List<Map<String, BigDecimal>> startsNewestFirst) {
    Objects.requireNonNull(participantId, "Идентификатор участника не указан");
    Objects.requireNonNull(startsNewestFirst, "Список стартов не указан");
    int windowLength = Math.min(size, startsNewestFirst.size());
    return IntStream.range(0, windowLength)
        .mapToObj(position -> new WindowRank(
            startsNewestFirst.get(position).getOrDefault(participantId, BigDecimal.ZERO),
            coefficientOf(position)))
        .toList();
  }

  private static List<BigDecimal> coefficientsOf(int size, BigDecimal minCoefficient) {
    if (size == 1) {
      return List.of(BigDecimal.ONE);
    }
    BigDecimal decline = BigDecimal.ONE.subtract(minCoefficient);
    return IntStream.range(0, size)
        .mapToObj(position -> BigDecimal.ONE.subtract(decline.multiply(BigDecimal.valueOf(position))
            .divide(BigDecimal.valueOf(size - 1L), COEFFICIENT_SCALE, RoundingMode.HALF_UP)))
        .toList();
  }

  private static BigDecimal fractionOf(BigDecimal value, String title) {
    if (value == null || value.signum() <= 0 || value.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException(title + " должен быть больше 0 и не больше 1, а задан: " + value);
    }
    return value;
  }
}
