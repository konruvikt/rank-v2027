package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Logger;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.Gender;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;

class ParticipantIdMapperTest {

  private final ParticipantIdMapper mapper = new ParticipantIdMapper();
  private final List<String> loggedMessages = new ArrayList<>();
  private final Handler capturingHandler = new Handler() {
    @Override
    public void publish(LogRecord record) {
      loggedMessages.add(record.getMessage());
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
    }
  };

  @BeforeEach
  void captureLog() {
    Logger.getLogger(ParticipantIdMapper.class.getName()).addHandler(capturingHandler);
  }

  @AfterEach
  void releaseLog() {
    Logger.getLogger(ParticipantIdMapper.class.getName()).removeHandler(capturingHandler);
  }

  // Этап 1: пол, фамилия, имя и год рождения. Команда на этом этапе не участвует.
  // В листе: p1 «Петров Иван 2010, Лидер, M16»; w1 «Петров Иван 2010, Istoc, W16» (отсеивается полом);
  // p2 «Петров Игорь 2010, Лидер, M16» (отсеивается именем). Совпадает только p1.
  @Test
  void firstStageMatchesGenderLastNameFirstNameAndBirthYear() {
    RatingSheets sheet = sheet(
        entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16),
        entry("w1", "Иван", "Петров", 2010, "Istoc", AgeGenderGroup.W16),
        entry("p2", "Игорь", "Петров", 2010, "Лидер", AgeGenderGroup.M16));

    assertEquals("p1", mapper.findParticipantId("Петров", "Иван", 2010, "Лидер", Gender.MALE, sheet));
  }

  // Команда не входит в первый этап: у p1 в листе команда «Лидер», в протоколе «Istoc», остальное совпадает.
  // Этап 1 находит p1 по полу, фамилии, имени и году, команду не сравнивает.
  @Test
  void teamIsNotCheckedOnFirstStage() {
    RatingSheets sheet = sheet(entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16));

    assertEquals("p1", mapper.findParticipantId("Петров", "Иван", 2010, "Istoc", Gender.MALE, sheet));
  }

  // Этап 2 без имени: фамилия «Петров», год 2010, команда «Лидер» совпадают с p1; имя в протоколе «Ив» не совпадает.
  // Этап 1 не находит ничего (имя), поэтому ищем по сочетанию «пол, фамилия, год, команда».
  @Test
  void secondStageSkipsFirstName() {
    RatingSheets sheet = sheet(entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16));

    assertEquals("p1", mapper.findParticipantId("Петров", "Ив", 2010, "Лидер", Gender.MALE, sheet));
  }

  // Этап 2 без фамилии: имя «Иван», год 2010 и команда «Лидер» совпадают с p1; фамилия «Петрова» не совпадает.
  @Test
  void secondStageSkipsLastName() {
    RatingSheets sheet = sheet(entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16));

    assertEquals("p1", mapper.findParticipantId("Петрова", "Иван", 2010, "Лидер", Gender.MALE, sheet));
  }

  // Этап 2 без года рождения: фамилия «Петров», имя «Иван» и команда «Лидер» совпадают с p1; год 2011 не совпадает.
  @Test
  void secondStageSkipsBirthYear() {
    RatingSheets sheet = sheet(entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16));

    assertEquals("p1", mapper.findParticipantId("Петров", "Иван", 2011, "Лидер", Gender.MALE, sheet));
  }

  // Пол участвует в каждом сочетании. В листе только мужчина p1 «Петров Иван 2010, Лидер».
  // Женщина с теми же фамилией, именем (с опечаткой «Ив»), годом и командой не должна найти p1 на этапе 2.
  @Test
  void genderIsRequiredOnSecondStage() {
    RatingSheets sheet = sheet(entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16));

    assertNull(mapper.findParticipantId("Петров", "Ив", 2010, "Лидер", Gender.FEMALE, sheet));
  }

  // Этап 1 находит двух: p1 «Петров Иван 2010, Лидер, текущий ранг 10» и p2 «Петров Иван 2010, Istoc, текущий ранг 20», оба M16.
  // Берём запись с бо́льшим текущим рангом: p2 (20 > 10). Новый id не создаётся, в логе есть оба кандидата и выбранный ранг.
  @Test
  void ambiguousFirstStagePicksEntryWithHigherCurrentRankAndLogsAllFoundEntries() {
    RatingSheets sheet = sheet(
        entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("10")),
        entry("p2", "Иван", "Петров", 2010, "Istoc", AgeGenderGroup.M16, new BigDecimal("20")));

    assertEquals("p2", mapper.findParticipantId("Петров", "Иван", 2010, "Лидер", Gender.MALE, sheet));

    assertEquals(1, loggedMessages.size());
    String message = loggedMessages.get(0);
    assertTrue(message.contains("Петров Иван"));
    assertTrue(message.contains("p1"));
    assertTrue(message.contains("p2"));
  }

  // Этап 1 пуст. Этап 2 без имени: p1 «Петров Иван 2010, Лидер, ранг 5» и p2 «Петров Игорь 2010, Лидер, ранг 7»
  // оба совпадают по «пол, фамилия, год, команда». Берём p2 (7 > 5), лог содержит оба id.
  @Test
  void ambiguousSecondStagePicksEntryWithHigherCurrentRankAndLogsAllFoundEntries() {
    RatingSheets sheet = sheet(
        entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("5")),
        entry("p2", "Игорь", "Петров", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("7")));

    assertEquals("p2", mapper.findParticipantId("Петров", "Ив", 2010, "Лидер", Gender.MALE, sheet));

    assertEquals(1, loggedMessages.size());
    assertTrue(loggedMessages.get(0).contains("p1"));
    assertTrue(loggedMessages.get(0).contains("p2"));
  }

  // Равный текущий ранг у p1 и p2 (оба 10). Побеждает первая запись листа, результат детерминирован.
  @Test
  void ambiguousMatchWithEqualCurrentRankPicksFirstEntryOfSheet() {
    RatingSheets sheet = sheet(
        entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("10")),
        entry("p2", "Иван", "Петров", 2010, "Istoc", AgeGenderGroup.M16, new BigDecimal("10")));

    assertEquals("p1", mapper.findParticipantId("Петров", "Иван", 2010, "Лидер", Gender.MALE, sheet));
    assertEquals(1, loggedMessages.size());
  }

  // Трое кандидатов на этапе 1 с рангами 3, 30 и 12: побеждает p2 (30), новый id не создаётся, лог один.
  @Test
  void ambiguousMatchOfThreeEntriesPicksHighestCurrentRank() {
    RatingSheets sheet = sheet(
        entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("3")),
        entry("p2", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("30")),
        entry("p3", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("12")));

    assertEquals("p2", mapper.findParticipantId("Петров", "Иван", 2010, "Лидер", Gender.MALE, sheet));
    assertEquals(1, loggedMessages.size());
  }

  // Петров Иван 2010 (ранг 10, id p1) и Петров Иван 2010 (ранг 20, id p2) — два участника протокола с одинаковыми ФИО.
  // Первый участник получает p2 (больший ранг). Второй не может взять p2, остаётся p1 — так ни один id не назначается дважды.
  @Test
  void highestRankEntryTakenByOneParticipantIsNotGivenToAnotherParticipant() {
    RatingSheets sheet = sheet(
        entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("10")),
        entry("p2", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16, new BigDecimal("20")));

    List<String> ids = mapper.findParticipantIds(List.of(
        new ParticipantIdMapper.Query("Петров", "Иван", 2010, "Лидер", Gender.MALE),
        new ParticipantIdMapper.Query("Петров", "Иван", 2010, "Лидер", Gender.MALE)), sheet);

    assertEquals(Arrays.asList("p2", "p1"), ids);
  }

  // Ни один этап не находит совпадения: в листе другой участник с другими фамилией и годом.
  @Test
  void notFoundReturnsNullWithoutLogging() {
    RatingSheets sheet = sheet(entry("p1", "Иван", "Сидоров", 1990, "Лидер", AgeGenderGroup.M35));

    assertNull(mapper.findParticipantId("Петров", "Иван", 2010, "Лидер", Gender.MALE, sheet));
    assertTrue(loggedMessages.isEmpty());
  }

  // Регистр не важен: в протоколе «ПЕТРОВ», «иван», команда «лидер», в листе «Петров Иван», команда «Лидер».
  // Этап 1 находит p1: фамилия и имя сравниваются без учёта регистра, год и пол совпадают.
  @Test
  void matchingIgnoresLetterCaseOfLastNameFirstNameAndTeam() {
    RatingSheets sheet = sheet(entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16));

    assertEquals("p1", mapper.findParticipantId("ПЕТРОВ", "иван", 2010, "лидер", Gender.MALE, sheet));
  }

  // Регистр не важен и на этапе 2: имя «Ив» не совпадает, поэтому ищем по «пол, фамилия, год, команда»
  // в записях «петров», «2010», «ЛИДЕР» — p1 находится.
  @Test
  void matchingIgnoresLetterCaseOnSecondStage() {
    RatingSheets sheet = sheet(entry("p1", "Иван", "Петров", 2010, "Лидер", AgeGenderGroup.M16));

    assertEquals("p1", mapper.findParticipantId("петров", "Ив", 2010, "ЛИДЕР", Gender.MALE, sheet));
  }

  // Пустой лист ранга: участника нет ни на одном этапе, возвращаем null.
  @Test
  void emptySheetReturnsNull() {
    RatingSheets sheet = sheet();

    assertNull(mapper.findParticipantId("Петров", "Иван", 2010, "Лидер", Gender.MALE, sheet));
  }

  // Две сёстры «Леонтьева» 2014 г.р., команда «Кандалакша СШ». В листе только Марина (id 27), протокол содержит обеих.
  // Марина совпадает по имени и фамилии (этап 1). Ирина на этапе 2 совпала бы с той же записью по фамилии, году и команде,
  // но запись уже занята Мариной, поэтому Ирина не получает чужой id: результат null (будет назначен новый id).
  @Test
  void fallbackStageDoesNotTakeRecordAlreadyMatchedToAnotherParticipant() {
    RatingSheets sheet = sheet(entry("27", "Марина", "Леонтьева", 2014, "Кандалакша СШ", AgeGenderGroup.W12));

    List<String> ids = mapper.findParticipantIds(List.of(
        new ParticipantIdMapper.Query("Леонтьева", "Марина", 2014, "Кандалакша СШ", Gender.FEMALE),
        new ParticipantIdMapper.Query("Леонтьева", "Ирина", 2014, "Кандалакша СШ", Gender.FEMALE)), sheet);

    assertEquals(Arrays.asList("27", null), ids);
    assertTrue(loggedMessages.isEmpty());
  }

  private static RatingSheets sheet(RatingEntry... entries) {
    return RatingSheets.of(RatingSeries.FOREST, List.of(entries));
  }

  private static RatingEntry entry(String id, String firstName, String lastName, Integer birthYear, String team,
      AgeGenderGroup group) {
    return entry(id, firstName, lastName, birthYear, team, group, BigDecimal.TEN);
  }

  private static RatingEntry entry(String id, String firstName, String lastName, Integer birthYear, String team,
      AgeGenderGroup group, BigDecimal currentRank) {
    return new RatingEntry(id, firstName, lastName, birthYear, team, group, currentRank);
  }
}
