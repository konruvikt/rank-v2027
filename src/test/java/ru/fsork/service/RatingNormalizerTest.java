package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.RatingEntry;

class RatingNormalizerTest {

  private final RatingNormalizer normalizer = new RatingNormalizer();

  // Лидер с ТР 80 становится 100. Остальные масштабируются пропорционально: коэффициент 100 / 80 = 1,25.
  // 60 × 1,25 = 75,00; 40 × 1,25 = 50,00.
  @Test
  void leaderBecomesHundredAndOthersScaleProportionally() {
    List<RatingEntry> result = normalizer.normalize(List.of(entry("a", "80"), entry("b", "60"), entry("c", "40")));

    assertRank("100.00", result, "a");
    assertRank("75.00", result, "b");
    assertRank("50.00", result, "c");
  }

  // Лидер с ТР 103,2: коэффициент 100 / 103,2 ≈ 0,968992. Участник с 50 → 50 × 100 / 103,2 = 48,4496… → 48,45 (HALF_UP).
  @Test
  void scaledRanksAreRoundedHalfUpToTwoDecimals() {
    List<RatingEntry> result = normalizer.normalize(List.of(entry("a", "103.2"), entry("b", "50")));

    assertRank("100.00", result, "a");
    assertRank("48.45", result, "b");
  }

  // Лидер с ТР 0 не может быть масштабирован (деление на ноль): значения остаются без изменений.
  @Test
  void zeroLeaderLeavesRanksUnchanged() {
    List<RatingEntry> result = normalizer.normalize(List.of(entry("a", "0"), entry("b", "0")));

    assertRank("0.00", result, "a");
    assertRank("0.00", result, "b");
  }

  // Пустой лист остаётся пустым.
  @Test
  void emptySheetStaysEmpty() {
    assertEquals(0, normalizer.normalize(List.of()).size());
  }

  // Нормировка не меняет Ri (competitionRank): Ri — кэш для следующих стартов и остаётся исходным.
  @Test
  void competitionRankIsNotNormalized() {
    RatingEntry leader = entry("a", "80").withCompetitionRank(new BigDecimal("80"));

    List<RatingEntry> result = normalizer.normalize(List.of(leader));

    assertRank("100.00", result, "a");
    assertEquals(0, new BigDecimal("80.00").compareTo(result.get(0).competitionRank()));
  }

  private static RatingEntry entry(String id, String rank) {
    return new RatingEntry(id, "Иван", "Иванов " + id, 2005, "Команда", AgeGenderGroup.M18, new BigDecimal(rank));
  }

  private static void assertRank(String expected, List<RatingEntry> entries, String id) {
    RatingEntry entry = entries.stream().filter(e -> e.participantId().equals(id)).findFirst().orElseThrow();
    assertEquals(expected, entry.currentRank().setScale(2).toPlainString());
  }
}
