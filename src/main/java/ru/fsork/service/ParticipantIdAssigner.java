package ru.fsork.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;

/**
 * Назначает id участникам протокола, которые не найдены в предыдущем ранге.
 * Новому участнику присваивается случайный UUID: он не зависит от уже выданных id, поэтому id не переиспользуются.
 */
public class ParticipantIdAssigner {

  /**
   * @param protocol протокол, участники которого сопоставлены с рангом; id может быть null
   * @return протокол, в котором всем участникам назначен id
   */
  public CompetitionProtocol assignIds(CompetitionProtocol protocol) {
    Objects.requireNonNull(protocol, "Протокол не указан");
    List<GroupResults> groups = new ArrayList<>();
    for (GroupResults group : protocol.groupResults()) {
      groups.add(withIds(group));
    }
    return new CompetitionProtocol(protocol.competition(), groups, protocol.ignoredResults(),
        protocol.appliedCorrections());
  }

  private static GroupResults withIds(GroupResults group) {
    List<ParticipantResult> participants = new ArrayList<>();
    for (ParticipantResult participant : group.participants()) {
      if (participant.participantId() == null) {
        participants.add(participant.withParticipantId(UUID.randomUUID().toString()));
      } else {
        participants.add(participant);
      }
    }
    return new GroupResults(group.group(), participants);
  }
}
