package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.Competition;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheet;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.StartType;

class ProtocolParserServiceTest {

  private static final String ONEGO_SPRING_PROTOCOL = "FOREST/2026/20260502_Онежская_весна_классика/20260502 Онежская весна классика.pdf";
  private static final String MISSING_PROTOCOL = "FOREST/2026/20260101_Несуществующий_турнир/20260101 Несуществующий турнир.pdf";

  private static final RatingSheets EMPTY_SHEET = RatingSheets.of(RatingSeries.FOREST, List.of());

  private final ProtocolParserService service = new ProtocolParserService();

  // Имя файла «20260502 Онежская весна классика.pdf»: дата 20260502 → 2 мая 2026, название — «Онежская весна классика».
  // Уровень, зачёт и тип старта передаются вызывающим кодом и в PDF не извлекаются.
  @Test
  void competitionIsBuiltFromFileNameAndPassedParameters() {
    Competition competition = parseOnegoSpring().competition();

    assertEquals("Онежская весна классика", competition.name());
    assertEquals(LocalDate.of(2026, 5, 2), competition.date());
    assertEquals(StartType.SEPARATE, competition.startType());
    assertEquals(RatingSeries.FOREST, competition.series());
    assertEquals(CompetitionLevel.ONEGO_SPRING, competition.level());
  }

  // В протоколе 10 женских групп (Ж10RR…Ж55) и 10 мужских (М10RR…М55) — итого 20.
  // Открытый класс «О - КЛАСС» в результат не попадает. Порядок групп — как в протоколе.
  @Test
  void twentyAgeGroupsAreParsedAndOpenClassIsExcluded() {
    List<AgeGroup> groups = parseOnegoSpring().groupResults().stream()
        .map(GroupResults::group)
        .toList();

    assertEquals(20, groups.size());
    assertEquals(AgeGroup.W10, groups.get(0));
    assertEquals(AgeGroup.M55, groups.get(19));
  }

  // Ж10RR: строки п/п 1–19 — 19 участников. Первый: Вангонен Полина, место 1, время 00:15:30 = 930 с.
  @Test
  void firstParticipantOfFirstGroupIsParsedCompletely() {
    GroupResults group = findGroup(parseOnegoSpring(), AgeGroup.W10);

    assertEquals(19, group.participants().size());
    ParticipantResult winner = group.participants().get(0);
    assertNull(winner.participantId());
    assertEquals("Вангонен", winner.lastName());
    assertEquals("Полина", winner.firstName());
    assertEquals(ParticipantStatus.FINISHED, winner.status());
    assertEquals(1, winner.place());
    assertEquals(Duration.ofSeconds(930), winner.time());
  }

  // М12RT: строки 17 и 18 — «Нефёдов Антон» и «Мельников Степан» со статусом «cнят» (латинская c), то есть DNF.
  @Test
  void withdrawnParticipantsOfRealProtocolAreDnf() {
    GroupResults group = findGroup(parseOnegoSpring(), AgeGroup.M12);

    List<String> dnfNames = group.participants().stream()
        .filter(participant -> participant.status() == ParticipantStatus.DNF)
        .map(participant -> participant.lastName() + " " + participant.firstName())
        .toList();

    assertEquals(List.of("Нефёдов Антон", "Мельников Степан"), dnfNames);
  }

  // Группа М20 в PDF пуста: она сохраняется в результате с нулём участников.
  @Test
  void emptyGroupOfRealProtocolHasNoParticipants() {
    GroupResults group = findGroup(parseOnegoSpring(), AgeGroup.M20);

    assertTrue(group.participants().isEmpty());
  }

  // Ж10RR, строка 1: «Вангонен Полина 2016 1ю Лидер 835» → год 2016, команда «Лидер» (разряд 1ю отбрасывается).
  // Ж16, строка 1: «Куновская Милана 2010 кмс Istoc 414» → год 2010, команда «Istoc» (разряд кмс отбрасывается).
  @Test
  void birthYearAndTeamOfRealProtocolAreParsed() {
    ParticipantResult winner = findGroup(parseOnegoSpring(), AgeGroup.W10).participants().get(0);
    ParticipantResult w16First = findGroup(parseOnegoSpring(), AgeGroup.W16).participants().get(0);

    assertEquals(2016, winner.birthYear());
    assertEquals("Лидер", winner.team());
    assertEquals("Куновская", w16First.lastName());
    assertEquals(2010, w16First.birthYear());
    assertEquals("Istoc", w16First.team());
  }

  // Файл, которого нет в ресурсах, даёт ошибку с путём относительно ресурсов, по которому его искали.
  @Test
  void missingFileIsReportedWithRussianMessage() {
    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> service.parse(MISSING_PROTOCOL,
            CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("не найден"), exception.getMessage());
    assertTrue(exception.getMessage().contains(MISSING_PROTOCOL), exception.getMessage());
  }

  // Имя без даты в начале не позволяет определить дату соревнования. Ошибка должна объяснить правильный формат.
  @Test
  void fileNameWithoutDatePrefixIsRejectedWithFormatHint() {
    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> service.parse("Онежская весна.pdf",
            CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("ГГГГММДД название.pdf"), exception.getMessage());
  }

  private CompetitionProtocol parseOnegoSpring() {
    return service.parse(ONEGO_SPRING_PROTOCOL,
        CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE, EMPTY_SHEET);
  }

  private static GroupResults findGroup(CompetitionProtocol protocol, AgeGroup ageGroup) {
    return protocol.groupResults().stream()
        .filter(group -> group.group() == ageGroup)
        .findFirst()
        .orElseThrow(() -> new AssertionError("Группа " + ageGroup + " не найдена в протоколе"));
  }
}
