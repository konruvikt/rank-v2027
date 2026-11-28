package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.Competition;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.StartType;

class ProtocolParserServiceTest {

  private static final String PROTOCOL = "FOREST/2026/20260502_Онежская_весна_классика/20260502 Онежская весна классика.pdf";
  private static final String MISSING_PROTOCOL = "несуществующая_папка_соревнований/20260101 Несуществующий турнир.pdf";

  // Синтетический протокол: все фамилии и команды вымышленные, структура строк совпадает с PDF-протоколом.
  // Групп пять: Ж10, Ж16, М12, М20 (пустая), М21. Открытый класс «О - КЛАСС» в результат не попадает.
  // Участников: Ж10 — 3 (строка 13 «РЕРЕЗВ» пропущена), Ж16 — 1, М12 — 2, М20 — 0, М21 — 1, итого 7.
  private static final String SYNTHETIC_TEXT = """
      Онежская весна 2026 - Кросс - классика (0830021811Я) -
      02.05.2026
      Ж10RR
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      1 Алексеева Вера 2016 1ю Лидер 835 00:15:30 1 40
      2 Белова Дарья 2016 2р Истоки 836 00:16:10 2 +0:40 38
      12 Смирнова Ксения 2016 Истоки 830 н/с
      13 РЕРЕЗВ 733 н/с
      Ж16
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      1 Куликова Милана 2010 кмс Istoc 414 00:20:00 1 40
      М12RT
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      1 Васильев Илья 2014 кмс Лидер 712 00:14:00 1 40
      2 Громов Пётр 2014 1р Истоки 713 снят
      М20
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      М21
      п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки
      1 Жуков Антон 2005 мс Лидер 117 00:35:35 1 40
      О - КЛАСС
      1 Зайцев Иван 1998 Лидер 1 00:30:00 1 40
      """;

  private static final RatingSheets EMPTY_SHEET = RatingSheets.of(RatingSeries.FOREST, List.of());

  private final ProtocolParserService service = new ProtocolParserService(path -> SYNTHETIC_TEXT);

  // Имя файла «20260502 Онежская весна классика.pdf»: дата 20260502 → 2 мая 2026, название — «Онежская весна классика».
  // Уровень, зачёт и тип старта передаются вызывающим кодом и в PDF не извлекаются.
  @Test
  void competitionIsBuiltFromFileNameAndPassedParameters() {
    Competition competition = parseSynthetic().competition();

    assertEquals("Онежская весна классика", competition.name());
    assertEquals(LocalDate.of(2026, 5, 2), competition.date());
    assertEquals(StartType.SEPARATE, competition.startType());
    assertEquals(RatingSeries.FOREST, competition.series());
    assertEquals(CompetitionLevel.ONEGO_SPRING, competition.level());
  }

  // Пять групп в порядке протокола; открытый класс «О - КЛАСС» исключён, поэтому Зайцев в результат не попадает.
  @Test
  void ageGroupsAreParsedInProtocolOrderAndOpenClassIsExcluded() {
    List<AgeGenderGroup> groups = parseSynthetic().groupResults().stream()
        .map(GroupResults::group)
        .toList();

    assertEquals(List.of(AgeGenderGroup.W10, AgeGenderGroup.W16, AgeGenderGroup.M12, AgeGenderGroup.M20, AgeGenderGroup.M21), groups);
  }

  // Ж10: строка 1 — Алексеева, место 1, время 00:15:30 = 15 мин 30 с = 930 с. Строка 13 «РЕРЕЗВ» не попадает в группу.
  @Test
  void firstParticipantOfFirstGroupIsParsedCompletely() {
    GroupResults group = findGroup(parseSynthetic(), AgeGenderGroup.W10);

    assertEquals(3, group.participants().size());
    ParticipantResult winner = group.participants().get(0);
    assertNull(winner.participantId());
    assertEquals("Алексеева", winner.lastName());
    assertEquals("Вера", winner.firstName());
    assertEquals(ParticipantStatus.FINISHED, winner.status());
    assertEquals(1, winner.place());
    assertEquals(Duration.ofSeconds(930), winner.time());
  }

  // М12RT: строка 2 — «Громов Пётр» со статусом «снят», то есть сход (DNF). Строка 1 — финишировавший Васильев.
  @Test
  void withdrawnParticipantIsDnf() {
    GroupResults group = findGroup(parseSynthetic(), AgeGenderGroup.M12);

    List<String> dnfNames = group.participants().stream()
        .filter(participant -> participant.status() == ParticipantStatus.DNF)
        .map(participant -> participant.lastName() + " " + participant.firstName())
        .toList();

    assertEquals(List.of("Громов Пётр"), dnfNames);
  }

  // Группа М20 в протоколе пуста (есть только заголовки): она сохраняется в результате с нулём участников.
  @Test
  void emptyGroupIsKeptWithNoParticipants() {
    GroupResults group = findGroup(parseSynthetic(), AgeGenderGroup.M20);

    assertTrue(group.participants().isEmpty());
  }

  // Ж10, строка 1: «Алексеева Вера 2016 1ю Лидер 835» → год 2016, команда «Лидер» (разряд 1ю отбрасывается).
  // Ж16, строка 1: «Куликова Милана 2010 кмс Istoc 414» → год 2010, команда «Istoc» (разряд кмс отбрасывается).
  @Test
  void birthYearAndTeamAreParsed() {
    ParticipantResult winner = findGroup(parseSynthetic(), AgeGenderGroup.W10).participants().get(0);
    ParticipantResult w16First = findGroup(parseSynthetic(), AgeGenderGroup.W16).participants().get(0);

    assertEquals(2016, winner.birthYear());
    assertEquals("Лидер", winner.team());
    assertEquals("Куликова", w16First.lastName());
    assertEquals(2010, w16First.birthYear());
    assertEquals("Istoc", w16First.team());
  }

  // Файл, которого нет на диске, даёт ошибку на русском языке с путём, по которому его искали.
  // Используется реальный источник текста (чтение PDF с диска), поэтому несуществующий путь не находится.
  @Test
  void missingFileIsReportedWithRussianMessage() {
    ProtocolParserService realService = new ProtocolParserService();
    String missing = Path.of(MISSING_PROTOCOL).toString();

    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> realService.parse(missing,
            CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("не найден"), exception.getMessage());
    assertTrue(exception.getMessage().contains(missing), exception.getMessage());
  }

  // Важна только дата в начале имени (8 цифр ГГГГММДД). Разделитель и остальная часть имени любые:
  // «20260517_ResultList.pdf» → дата 17 мая 2026, название «ResultList» (символ «_» после даты отбрасывается).
  @Test
  void fileNameWithUnderscoreAfterDateIsAccepted() {
    CompetitionProtocol protocol = new ProtocolParserService(path -> SYNTHETIC_TEXT).parse(
        "FOREST/2026/20260517_ResultList/20260517_ResultList.pdf",
        CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE, EMPTY_SHEET);

    assertEquals(LocalDate.of(2026, 5, 17), protocol.competition().date());
    assertEquals("ResultList", protocol.competition().name());
  }

  // Имя без даты в начале не позволяет определить дату соревнования. Ошибка должна объяснить правильный формат.
  @Test
  void fileNameWithoutDatePrefixIsRejectedWithFormatHint() {
    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> service.parse("Онежская весна.pdf",
            CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains("начинаться с даты ГГГГММДД"), exception.getMessage());
  }

  // Файл corrections.txt в папке протокола отсутствует: значения из PDF остаются как есть, список исправлений пуст.
  @Test
  void protocolWithoutCorrectionsFileKeepsParsedValues(@TempDir Path folder) {
    CompetitionProtocol protocol = service.parse(folder.resolve("20260502 Тест.pdf").toString(),
        CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE, EMPTY_SHEET);

    assertEquals("Куликова", findGroup(protocol, AgeGenderGroup.W16).participants().get(0).lastName());
    assertTrue(protocol.appliedCorrections().isEmpty());
  }

  // Файл corrections.txt лежит в той же папке, что и протокол. Исправление №1 меняет фамилию Куликовой на «Крылова»
  // и команду «Istoc» на «Лидер» (группа Ж16). После парсинга участник записан с новыми значениями,
  // а описание исправления попадает в список примененных.
  @Test
  void correctionsFileInProtocolFolderChangesParsedValues(@TempDir Path folder) throws Exception {
    writeCorrections(folder, """
        1
        old_values
        Группа = Ж16
        Фамилия = Куликова
        Имя = Милана
        Год рождения = 2010
        new_values
        Фамилия = Крылова
        Команда = Лидер
        """);

    CompetitionProtocol protocol = service.parse(folder.resolve("20260502 Тест.pdf").toString(),
        CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE, EMPTY_SHEET);

    ParticipantResult changed = findGroup(protocol, AgeGenderGroup.W16).participants().get(0);
    assertEquals("Крылова", changed.lastName());
    assertEquals("Лидер", changed.team());
    assertEquals(2010, changed.birthYear());
    assertEquals(List.of("группа Ж16; Куликова Милана; фамилия «Куликова» → «Крылова»; команда «Istoc» → «Лидер»"),
        protocol.appliedCorrections());
  }

  // Файл исправлений с ошибкой (нет группы в old_values) не даёт молча пропустить исправление:
  // ошибка на русском языке называет файл и причину.
  @Test
  void brokenCorrectionsFileIsReportedWithRussianMessage(@TempDir Path folder) throws Exception {
    writeCorrections(folder, """
        1
        old_values
        Фамилия = Куликова
        new_values
        Фамилия = Крылова
        """);

    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> service.parse(folder.resolve("20260502 Тест.pdf").toString(),
            CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE, EMPTY_SHEET));

    assertTrue(exception.getMessage().contains(ParticipantCorrectionsReader.FILE_NAME), exception.getMessage());
    assertTrue(exception.getMessage().contains("в old_values не указана группа"), exception.getMessage());
  }

  private static void writeCorrections(Path folder, String text) throws Exception {
    Files.writeString(folder.resolve(ParticipantCorrectionsReader.FILE_NAME), text);
  }

  private CompetitionProtocol parseSynthetic() {
    return service.parse(PROTOCOL,
        CompetitionLevel.ONEGO_SPRING, RatingSeries.FOREST, StartType.SEPARATE, EMPTY_SHEET);
  }

  private static GroupResults findGroup(CompetitionProtocol protocol, AgeGenderGroup ageGroup) {
    return protocol.groupResults().stream()
        .filter(group -> group.group() == ageGroup)
        .findFirst()
        .orElseThrow(() -> new AssertionError("Группа " + ageGroup + " не найдена в протоколе"));
  }
}
