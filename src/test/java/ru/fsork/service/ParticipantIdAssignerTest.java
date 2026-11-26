package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.Competition;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.StartType;

class ParticipantIdAssignerTest {

  private final ParticipantIdAssigner assigner = new ParticipantIdAssigner();

  // Новые участники получают UUID. Два новых участника получают разные UUID, существующий id «7» не затрагивается.
  @Test
  void newParticipantsGetUniqueUuids() {
    CompetitionProtocol protocol = protocol(
        group(AgeGenderGroup.M18, finished(null, "Новиков", "Олег"), finished(null, "Орлов", "Пётр")));

    List<String> ids = idsOf(assigner.assignIds(protocol));

    assertUuid(ids.get(0));
    assertUuid(ids.get(1));
    assertNotEquals(ids.get(0), ids.get(1));
  }

  // Участник с известным id «7» сохраняет его, новый участник получает UUID.
  @Test
  void participantWithKnownIdKeepsIt() {
    CompetitionProtocol protocol = protocol(
        group(AgeGenderGroup.M18, finished("7", "Иванов", "Иван"), finished(null, "Новиков", "Олег")));

    List<String> ids = idsOf(assigner.assignIds(protocol));

    assertEquals("7", ids.get(0));
    assertUuid(ids.get(1));
  }

  // UUID назначается независимо от группы: участники M18, W18 и M35 получают три разных UUID.
  @Test
  void uuidsAreUniqueAcrossGroups() {
    CompetitionProtocol protocol = protocol(
        group(AgeGenderGroup.M18, finished(null, "Новиков", "Олег")),
        group(AgeGenderGroup.W18, finished(null, "Смирнова", "Мария")),
        group(AgeGenderGroup.M35, finished(null, "Сидоров", "Андрей")));

    List<String> ids = idsOf(assigner.assignIds(protocol));

    ids.forEach(ParticipantIdAssignerTest::assertUuid);
    assertEquals(3, ids.stream().distinct().count());
  }

  // Участник, не стартовавший или сошедший с дистанции, тоже получает UUID: в протоколе не должно остаться участников без id.
  @Test
  void didNotStartParticipantAlsoGetsUuid() {
    CompetitionProtocol protocol = protocol(
        group(AgeGenderGroup.M18, finished(null, "Новиков", "Олег"), dnsParticipant(null, "Орлов", "Пётр")));

    List<String> ids = idsOf(assigner.assignIds(protocol));

    assertUuid(ids.get(0));
    assertUuid(ids.get(1));
  }

  @Test
  void protocolWithAllIdsKnownIsUnchanged() {
    CompetitionProtocol protocol = protocol(group(AgeGenderGroup.M18, finished("7", "Иванов", "Иван")));

    CompetitionProtocol result = assigner.assignIds(protocol);

    assertEquals(protocol, result);
  }

  private static ParticipantResult finished(String id, String lastName, String firstName) {
    return new ParticipantResult(id, firstName, lastName, 2000, "Команда", ParticipantStatus.FINISHED, 1,
        Duration.ofSeconds(100));
  }

  private static ParticipantResult dnsParticipant(String id, String lastName, String firstName) {
    return new ParticipantResult(id, firstName, lastName, 2000, "Команда", ParticipantStatus.DID_NOT_START,
        null, null);
  }

  private static GroupResults group(AgeGenderGroup group, ParticipantResult... participants) {
    return new GroupResults(group, List.of(participants));
  }

  private static CompetitionProtocol protocol(GroupResults... groups) {
    Competition competition = new Competition("Онежская весна", LocalDate.of(2026, 5, 2), StartType.SEPARATE,
        RatingSeries.FOREST, CompetitionLevel.ONEGO_SPRING);
    return new CompetitionProtocol(competition, List.of(groups));
  }

  private static List<String> idsOf(CompetitionProtocol protocol) {
    return protocol.groupResults().stream()
        .flatMap(group -> group.participants().stream())
        .map(ParticipantResult::participantId)
        .toList();
  }

  private static void assertUuid(String id) {
    assertTrue(id != null && id.equals(UUID.fromString(id).toString()), "Ожидался UUID, получено: " + id);
  }
}
