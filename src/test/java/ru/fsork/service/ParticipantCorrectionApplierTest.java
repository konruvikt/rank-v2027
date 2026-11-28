package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.SportRank;

class ParticipantCorrectionApplierTest {

  private final ParticipantCorrectionApplier applier = new ParticipantCorrectionApplier();

  // Базовый протокол группы М21 (год соревнований 2026, М21 — 2005 г.р. и моложе).
  // Иванов Иван 2005 г.р., команда «Лидер», разряд КМС, место 1, время 00:12:34 = 12·60 + 34 = 754 с.
  // Петров Пётр 2004 г.р., команда «Спартак», разряд 1, место 2, время 00:13:00 = 780 с.
  // Сидоров Сергей 2003 г.р., без команды и разряда, снят с дистанции (DNF) — места и времени нет.
  private static final ParticipantResult IVANOV = finished("m21-1", "Иванов", "Иван", 2005, "Лидер", SportRank.KMS, 1, 754);
  private static final ParticipantResult PETROV = finished("m21-2", "Петров", "Пётр", 2004, "Спартак", SportRank.FIRST, 2, 780);
  private static final ParticipantResult SIDOROV = new ParticipantResult(
      "m21-3", "Сергей", "Сидоров", 2003, "", null, ParticipantStatus.DNF, null, null);

  // Старые значения Иванова для поиска: три совпадения из трёх полей (фамилия, имя, год) — минимум для исправления.
  private static final Map<CorrectionField, String> IVANOV_OLD = Map.of(
      CorrectionField.LAST_NAME, "Иванов",
      CorrectionField.FIRST_NAME, "Иван",
      CorrectionField.BIRTH_YEAR, "2005");

  // Старые значения Петрова для поиска: фамилия, имя и год 2004 — три совпадения.
  private static final Map<CorrectionField, String> PETROV_OLD = Map.of(
      CorrectionField.LAST_NAME, "Петров",
      CorrectionField.FIRST_NAME, "Пётр",
      CorrectionField.BIRTH_YEAR, "2004");

  // Исправление №1: в протоколе фамилия «Иванов» (группа М21), после исправления — «Смирнов».
  // Все остальные поля Иванова — имя, год, команда, разряд, место, время — не меняются.
  @Test
  void lastNameIsChangedAndOtherFieldsAreKept() {
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21, IVANOV_OLD,
        Map.of(CorrectionField.LAST_NAME, "Смирнов"));

    List<ParticipantResult> participants = applyToM21(correction).groups().get(0).participants();

    assertEquals(finished("m21-1", "Смирнов", "Иван", 2005, "Лидер", SportRank.KMS, 1, 754), participants.get(0));
    assertEquals(PETROV, participants.get(1));
    assertEquals(SIDOROV, participants.get(2));
  }

  // Имя Иванова меняется с «Иван» на «Игорь»: фамилия и остальные поля остаются.
  @Test
  void firstNameIsChanged() {
    ParticipantResult changed = applyOneToIvanov(Map.of(CorrectionField.FIRST_NAME, "Игорь"));

    assertEquals(finished("m21-1", "Иванов", "Игорь", 2005, "Лидер", SportRank.KMS, 1, 754), changed);
  }

  // Год рождения 2005 меняется на 2006. Здесь проверяется только запись значения: допустимость года
  // для группы проверяет валидация парсера после применения исправлений.
  @Test
  void birthYearIsChanged() {
    ParticipantResult changed = applyOneToIvanov(Map.of(CorrectionField.BIRTH_YEAR, "2006"));

    assertEquals(2006, changed.birthYear());
  }

  // Команда «Лидер» меняется на «Спартак»: поле team заменяется полностью.
  @Test
  void teamIsChanged() {
    ParticipantResult changed = applyOneToIvanov(Map.of(CorrectionField.TEAM, "Спартак"));

    assertEquals("Спартак", changed.team());
  }

  // Разряд КМС меняется на МС: значение сопоставляется с таблицей разрядов SportRank.
  @Test
  void sportRankIsChanged() {
    ParticipantResult changed = applyOneToIvanov(Map.of(CorrectionField.SPORT_RANK, "МС"));

    assertEquals(SportRank.MS, changed.sportRank());
  }

  // Место 1 меняется на 3 — результат остаётся финишем, время 00:12:34 не меняется.
  @Test
  void placeIsChanged() {
    ParticipantResult changed = applyOneToIvanov(Map.of(CorrectionField.PLACE, "3"));

    assertEquals(3, changed.place());
    assertEquals(Duration.ofSeconds(754), changed.time());
  }

  // Результат 00:12:34 меняется на 00:12:00 = 720 с. Место остаётся 1.
  @Test
  void resultTimeIsChanged() {
    ParticipantResult changed = applyOneToIvanov(Map.of(CorrectionField.RESULT, "00:12:00"));

    assertEquals(Duration.ofSeconds(720), changed.time());
    assertEquals(1, changed.place());
  }

  // Пустые значения очищают поля: год рождения → null, команда → «», разряд → null.
  @Test
  void emptyValuesClearBirthYearTeamAndSportRank() {
    ParticipantResult changed = applyOneToIvanov(Map.of(
        CorrectionField.BIRTH_YEAR, "",
        CorrectionField.TEAM, "",
        CorrectionField.SPORT_RANK, ""));

    assertNull(changed.birthYear());
    assertEquals("", changed.team());
    assertNull(changed.sportRank());
  }

  // Результат меняется на «н/с» (не стартовал): статус DID_NOT_START, место и время очищаются вместе с результатом.
  @Test
  void resultChangedToDidNotStartNeedsPlaceCleared() {
    ParticipantResult changed = applyOneToIvanov(Map.of(CorrectionField.RESULT, "н/с", CorrectionField.PLACE, ""));

    assertEquals(ParticipantStatus.DID_NOT_START, changed.status());
    assertNull(changed.place());
    assertNull(changed.time());
  }

  // Результат меняется на «снят», место в исправлении не указано: место 1 очищается автоматически, статус DNF.
  @Test
  void dnfResultClearsPlaceAutomatically() {
    ParticipantResult changed = applyOneToIvanov(Map.of(CorrectionField.RESULT, "снят"));

    assertEquals(ParticipantStatus.DNF, changed.status());
    assertNull(changed.place());
    assertNull(changed.time());
  }

  // Противоречие: «снят» и явное место «3» в одном исправлении. Место у участника без финиша быть не может,
  // поэтому исправление не применяется, а не молча отбрасывает указанное место.
  @Test
  void dnfResultWithExplicitPlaceIsRejected() {
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21, IVANOV_OLD,
        Map.of(CorrectionField.RESULT, "снят", CorrectionField.PLACE, "3"));

    String message = assertThrows(ProtocolException.class, () -> applyToM21(correction)).getMessage();

    assertTrue(message.contains("Исправление №1"), message);
    assertTrue(message.contains("без финиша"), message);
  }

  // Описание содержит автоматическую очистку места: «снят» без указания места меняет место 1 на «пусто».
  @Test
  void descriptionShowsAutomaticallyClearedPlace() {
    Map<CorrectionField, String> newValues = new LinkedHashMap<>();
    newValues.put(CorrectionField.RESULT, "снят");
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21, IVANOV_OLD, newValues);

    List<String> descriptions = applyToM21(correction).descriptions();

    assertEquals(List.of("группа М21; Иванов Иван; результат «00:12:34» → «снят»; место «1» → «пусто»; "
        + "места после снятого сдвинуты: Петров Пётр «2» → «1»"), descriptions);
  }

  // «Снят» с очисткой места: статус DNF, это корректный результат без финиша.
  @Test
  void resultChangedToDnfWithPlaceCleared() {
    ParticipantResult changed = applyOneToIvanov(Map.of(CorrectionField.RESULT, "Снят", CorrectionField.PLACE, ""));

    assertEquals(ParticipantStatus.DNF, changed.status());
    assertNull(changed.place());
  }

  // Сидоров снят с дистанции (DNF, места нет). Исправление ставит ему время 00:20:00 без места.
  // Финишировавший участник обязан иметь место — ошибка указывает на поле «Место».
  // Старые значения Сидорова: фамилия, имя и год 2003 — три совпадения.
  @Test
  void finishResultWithoutPlaceIsRejected() {
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21,
        Map.of(CorrectionField.LAST_NAME, "Сидоров", CorrectionField.FIRST_NAME, "Сергей", CorrectionField.BIRTH_YEAR, "2003"),
        Map.of(CorrectionField.RESULT, "00:20:00"));

    String message = assertThrows(ProtocolException.class, () -> applyToM21(correction)).getMessage();

    assertTrue(message.contains("Место"), message);
  }

  // Снятие Петрова (место 2) в середине протокола: финишировавший Кузнецов (место 3) получает место 2.
  // Иванов (место 1) не меняется, Сидоров без финиша остаётся без места. Время Кузнецова 00:15:00 = 900 с не меняется.
  @Test
  void withdrawalInMiddleShiftsLaterFinishersPlaces() {
    ParticipantResult kuznetsov = finished("m21-5", "Кузнецов", "Андрей", 2004, "Лидер", null, 3, 900);
    GroupResults group = new GroupResults(AgeGenderGroup.M21, List.of(IVANOV, PETROV, kuznetsov, SIDOROV));
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21, PETROV_OLD, Map.of(CorrectionField.RESULT, "снят"));

    List<ParticipantResult> participants = applier.apply(List.of(correction), List.of(group)).groups().get(0).participants();

    assertEquals(1, participants.get(0).place());
    assertEquals(ParticipantStatus.DNF, participants.get(1).status());
    assertNull(participants.get(1).place());
    assertEquals(2, participants.get(2).place());
    assertEquals(Duration.ofSeconds(900), participants.get(2).time());
    assertNull(participants.get(3).place());
  }

  // Corner case: снят последний финишировавший (Кузнецов, место 3). Выше его мест нет, Иванов и Петров остаются на 1 и 2.
  @Test
  void withdrawalOfLastFinisherKeepsOtherPlaces() {
    ParticipantResult kuznetsov = finished("m21-5", "Кузнецов", "Андрей", 2004, "Лидер", null, 3, 900);
    GroupResults group = new GroupResults(AgeGenderGroup.M21, List.of(IVANOV, PETROV, kuznetsov, SIDOROV));
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21,
        Map.of(CorrectionField.LAST_NAME, "Кузнецов", CorrectionField.FIRST_NAME, "Андрей", CorrectionField.BIRTH_YEAR, "2004"),
        Map.of(CorrectionField.RESULT, "снят"));

    List<ParticipantResult> participants = applier.apply(List.of(correction), List.of(group)).groups().get(0).participants();

    assertEquals(1, participants.get(0).place());
    assertEquals(2, participants.get(1).place());
  }

  // Описание включает сдвиг в той же строке: Петров снят (место 2 → пусто), Кузнецов (место 3) получает место 2.
  @Test
  void descriptionShowsShiftedPlaces() {
    ParticipantResult kuznetsov = finished("m21-5", "Кузнецов", "Андрей", 2004, "Лидер", null, 3, 900);
    GroupResults group = new GroupResults(AgeGenderGroup.M21, List.of(IVANOV, PETROV, kuznetsov, SIDOROV));
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21, PETROV_OLD, Map.of(CorrectionField.RESULT, "снят"));

    List<String> descriptions = applier.apply(List.of(correction), List.of(group)).descriptions();

    assertEquals(List.of("группа М21; Петров Пётр; результат «00:13:00» → «снят»; место «2» → «пусто»; "
        + "места после снятого сдвинуты: Кузнецов Андрей «3» → «2»"), descriptions);
  }

  // Исправления применяются по порядку: исправление №2 ищет участника по значениям, которые записало исправление №1.
  // Иванов → Смирнов (старые: Иванов, Иван, 2005), затем Смирнов получает имя Сергей (старые: Смирнов, Иван, 2005).
  @Test
  void correctionsAreAppliedSequentially() {
    ParticipantCorrection first = correction(1, AgeGenderGroup.M21, IVANOV_OLD,
        Map.of(CorrectionField.LAST_NAME, "Смирнов"));
    ParticipantCorrection second = correction(2, AgeGenderGroup.M21,
        Map.of(CorrectionField.LAST_NAME, "Смирнов", CorrectionField.FIRST_NAME, "Иван", CorrectionField.BIRTH_YEAR, "2005"),
        Map.of(CorrectionField.FIRST_NAME, "Сергей"));

    ParticipantResult changed = applier.apply(List.of(first, second), List.of(m21())).groups().get(0).participants().get(0);

    assertEquals(finished("m21-1", "Смирнов", "Сергей", 2005, "Лидер", SportRank.KMS, 1, 754), changed);
  }

  // Поиск не учитывает регистр: «иванов», «иван» находят Иванова по трём полям, даже если регистр в протоколе другой.
  // Совпадают фамилия, имя и год — три совпадения, исправление применяется.
  @Test
  void searchIsCaseInsensitive() {
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21,
        Map.of(CorrectionField.LAST_NAME, "иванов", CorrectionField.FIRST_NAME, "ИВАН", CorrectionField.BIRTH_YEAR, "2005"),
        Map.of(CorrectionField.TEAM, "Спартак"));

    ParticipantResult changed = applyToM21(correction).groups().get(0).participants().get(0);

    assertEquals("Спартак", changed.team());
  }

  // Поиск требует хотя бы 3 совпадения из всех старых значений, а не все поля сразу.
  // Иванов: фамилия «Иванов», имя «Иван», год 2005 — 3 совпадения, команда «Спартак» не совпадает (у Иванова «Лидер»),
  // поэтому исправление находит его и ставит место 5.
  // Второй вариант: фамилия «Иванов» и результат «00:12:34» совпадают (2 из 4), команда и разряд «МС» не совпадают —
  // совпадений меньше трёх, участник не найден.
  @Test
  void searchNeedsAtLeastThreeMatchingOldValues() {
    ParticipantCorrection matching = correction(1, AgeGenderGroup.M21,
        Map.of(CorrectionField.LAST_NAME, "Иванов", CorrectionField.FIRST_NAME, "Иван",
            CorrectionField.BIRTH_YEAR, "2005", CorrectionField.TEAM, "Спартак"),
        Map.of(CorrectionField.PLACE, "5"));
    ParticipantCorrection notMatching = correction(2, AgeGenderGroup.M21,
        Map.of(CorrectionField.LAST_NAME, "Иванов", CorrectionField.TEAM, "Спартак",
            CorrectionField.SPORT_RANK, "МС", CorrectionField.RESULT, "00:12:34"),
        Map.of(CorrectionField.PLACE, "5"));

    assertEquals(5, applyToM21(matching).groups().get(0).participants().get(0).place());
    String message = assertThrows(ProtocolException.class, () -> applier.apply(List.of(notMatching), List.of(m21())))
        .getMessage();
    assertTrue(message.contains("нет участника"), message);
  }

  // В группе М21 нет участника «Кузнецов»: исправление не применяется, сообщение называет номер.
  // Совпадает только имя «Иван» и год 2005 (2 из 3) — этого недостаточно.
  @Test
  void correctionWithoutMatchingParticipantIsRejected() {
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21,
        Map.of(CorrectionField.LAST_NAME, "Кузнецов", CorrectionField.FIRST_NAME, "Иван", CorrectionField.BIRTH_YEAR, "2005"),
        Map.of(CorrectionField.TEAM, "Спартак"));

    String message = assertThrows(ProtocolException.class, () -> applyToM21(correction)).getMessage();

    assertTrue(message.contains("Исправление №1"), message);
    assertTrue(message.contains("нет участника"), message);
  }

  // Группа меняет поиск: Иванов есть в М21, но исправление указывает группу Ж21 — участника нет.
  @Test
  void groupMustMatchToFindParticipant() {
    ParticipantCorrection correction = correction(1, AgeGenderGroup.W21, IVANOV_OLD,
        Map.of(CorrectionField.TEAM, "Спартак"));

    String message = assertThrows(ProtocolException.class, () -> applyToM21(correction)).getMessage();

    assertTrue(message.contains("нет участника"), message);
  }

  // Corner case: в группе два Иванова с одинаковыми фамилией, командой и годом. Оба совпадают по трём полям —
  // выбрать участника нельзя, ошибка «несколько участников».
  // Иван 2005 Лидер и Андрей 2005 Лидер: по старым значениям «Иванов», «Лидер», 2005 у обоих по 3 совпадения.
  @Test
  void ambiguousSearchIsRejected() {
    ParticipantResult secondIvanov = finished("m21-4", "Иванов", "Андрей", 2005, "Лидер", null, 4, 900);
    GroupResults group = new GroupResults(AgeGenderGroup.M21, List.of(IVANOV, secondIvanov));
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21,
        Map.of(CorrectionField.LAST_NAME, "Иванов", CorrectionField.TEAM, "Лидер", CorrectionField.BIRTH_YEAR, "2005"),
        Map.of(CorrectionField.TEAM, "Спартак"));

    String message = assertThrows(ProtocolException.class, () -> applier.apply(List.of(correction), List.of(group)))
        .getMessage();

    assertTrue(message.contains("несколько участников"), message);
  }

  // Corner case: в old_values добавлено имя «Андрей». Андрей совпадает по 4 полям (фамилия, имя, команда, год),
  // Иван — по 3 (фамилия, команда, год). Оба подходят под порог в 3 совпадения, поэтому исправление не применяется:
  // участник с большим числом совпадений не выбирается, подходящих записей больше одной — ошибка «несколько участников».
  @Test
  void multipleQualifyingParticipantsAreRejectedEvenWithDifferentMatchCounts() {
    ParticipantResult secondIvanov = finished("m21-4", "Иванов", "Андрей", 2005, "Лидер", null, 4, 900);
    GroupResults group = new GroupResults(AgeGenderGroup.M21, List.of(IVANOV, secondIvanov));
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21,
        Map.of(CorrectionField.LAST_NAME, "Иванов", CorrectionField.FIRST_NAME, "Андрей",
            CorrectionField.TEAM, "Лидер", CorrectionField.BIRTH_YEAR, "2005"),
        Map.of(CorrectionField.TEAM, "Спартак"));

    String message = assertThrows(ProtocolException.class, () -> applier.apply(List.of(correction), List.of(group)))
        .getMessage();

    assertTrue(message.contains("несколько участников"), message);
  }

  // Описание каждого исправления: группа, поля в порядке файла, старое и новое значения. Пустое значение — «пусто».
  // Фамилия «Иванов» → «Петров», команда «Лидер» → «пусто».
  @Test
  void descriptionShowsOldAndNewValuesInFileOrder() {
    Map<CorrectionField, String> newValues = new LinkedHashMap<>();
    newValues.put(CorrectionField.LAST_NAME, "Петров");
    newValues.put(CorrectionField.TEAM, "");
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21, IVANOV_OLD, newValues);

    List<String> descriptions = applyToM21(correction).descriptions();

    assertEquals(List.of("группа М21; Иванов Иван; фамилия «Иванов» → «Петров»; команда «Лидер» → «пусто»"), descriptions);
  }

  // Описание результата: время 00:12:34 меняется на «н/с» с очисткой места.
  // Старое значение берётся из состояния до этого исправления, новое — текст из файла.
  @Test
  void descriptionShowsResultChange() {
    Map<CorrectionField, String> newValues = new LinkedHashMap<>();
    newValues.put(CorrectionField.RESULT, "н/с");
    newValues.put(CorrectionField.PLACE, "");
    ParticipantCorrection correction = correction(3, AgeGenderGroup.M21, IVANOV_OLD, newValues);

    List<String> descriptions = applyToM21(correction).descriptions();

    assertEquals(List.of("группа М21; Иванов Иван; результат «00:12:34» → «н/с»; место «1» → «пусто»; "
        + "места после снятого сдвинуты: Петров Пётр «2» → «1»"), descriptions);
  }

  // Пустой список исправлений: участники не меняются, описаний нет.
  @Test
  void noCorrectionsKeepsParticipants() {
    ParticipantCorrectionApplier.CorrectionResult result = applier.apply(List.of(), List.of(m21()));

    assertEquals(List.of(m21()), result.groups());
    assertEquals(List.of(), result.descriptions());
  }

  // Некорректные новые значения: для каждого поля ошибка называет поле, исправление не применяется.
  // Пустая фамилия, год 20x6, место 0, разряд 9, результат «ноль», пустой результат, время 00:00:00, время 00:61:00.
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "Фамилия|''",
      "Год рождения|20x6",
      "Место|0",
      "Разряд|9",
      "Результат|ноль",
      "Результат|''",
      "Результат|00:00:00",
      "Результат|00:61:00"
  })
  void invalidNewValueIsRejectedWithFieldName(String field, String value) {
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21, IVANOV_OLD,
        Map.of(CorrectionField.ofTitle(field).orElseThrow(), value));

    String message = assertThrows(ProtocolException.class, () -> applyToM21(correction)).getMessage();

    assertTrue(message.contains("Исправление №1"), message);
    assertTrue(message.contains(field), message);
  }

  private ParticipantCorrectionApplier.CorrectionResult applyToM21(ParticipantCorrection correction) {
    return applier.apply(List.of(correction), List.of(m21()));
  }

  private ParticipantResult applyOneToIvanov(Map<CorrectionField, String> newValues) {
    ParticipantCorrection correction = correction(1, AgeGenderGroup.M21, IVANOV_OLD, newValues);
    return applyToM21(correction).groups().get(0).participants().get(0);
  }

  private static GroupResults m21() {
    return new GroupResults(AgeGenderGroup.M21, List.of(IVANOV, PETROV, SIDOROV));
  }

  private static ParticipantCorrection correction(
      int number, AgeGenderGroup group, Map<CorrectionField, String> oldValues, Map<CorrectionField, String> newValues) {
    return new ParticipantCorrection(number, group, oldValues, newValues);
  }

  private static ParticipantResult finished(
      String id, String lastName, String firstName, int birthYear, String team, SportRank rank, int place, long seconds) {
    return new ParticipantResult(id, firstName, lastName, birthYear, team, rank,
        ParticipantStatus.FINISHED, place, Duration.ofSeconds(seconds));
  }
}
