package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.AgeGenderGroup;

class ParticipantCorrectionsReaderTest {

  private final ParticipantCorrectionsReader reader = new ParticipantCorrectionsReader();

  // Исправление №1: группа М21 и старые значения «Иванов Иван 2010» находят участника.
  // В new_values указана только фамилия — она меняется на «Петров». Имя и год рождения в new_values нет,
  // поэтому при применении они сохранят значения из протокола.
  @Test
  void singleCorrectionKeepsNumberGroupOldValuesAndChangedFieldsOnly() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        Имя = Иван
        Год рождения = 2010
        new_values
        Фамилия = Петров
        """;

    List<ParticipantCorrection> corrections = reader.parse(text);

    assertEquals(1, corrections.size());
    ParticipantCorrection correction = corrections.get(0);
    assertEquals(1, correction.number());
    assertEquals(AgeGenderGroup.M21, correction.group());
    assertEquals(Map.of(CorrectionField.LAST_NAME, "Иванов", CorrectionField.FIRST_NAME, "Иван",
        CorrectionField.BIRTH_YEAR, "2010"), correction.oldValues());
    assertEquals(Map.of(CorrectionField.LAST_NAME, "Петров"), correction.newValues());
  }

  // Два блока разделены пустыми строками (даже двумя подряд). Порядок блоков сохраняется: сначала №1, затем №2.
  // Блок №1: М21, старые Иванов/Иван/2005 (3 поля), новая фамилия Петров.
  // Блок №2: Ж14, старые место 3 / команда «Спартак» / год 2003 (3 поля), новые место 2 и команда «Лидер».
  @Test
  void correctionsSeparatedByBlankLinesAreReadInFileOrder() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        Имя = Иван
        Год рождения = 2005
        new_values
        Фамилия = Петров


        2
        old_values
        Группа = Ж14
        Место = 3
        Команда = Спартак
        Год рождения = 2003
        new_values
        Место = 2
        Команда = Лидер
        """;

    List<ParticipantCorrection> corrections = reader.parse(text);

    assertEquals(List.of(1, 2), corrections.stream().map(ParticipantCorrection::number).toList());
    assertEquals(AgeGenderGroup.W14, corrections.get(1).group());
    assertEquals(Map.of(CorrectionField.PLACE, "3", CorrectionField.TEAM, "Спартак",
        CorrectionField.BIRTH_YEAR, "2003"), corrections.get(1).oldValues());
    assertEquals(Map.of(CorrectionField.PLACE, "2", CorrectionField.TEAM, "Лидер"), corrections.get(1).newValues());
  }

  // Файл может начинаться с BOM (его добавляет Блокнот Windows), строки с «#» и комментарий между блоками пропускаются.
  // Итого два исправления: номера 1 и 2, комментарии в список не попадают.
  // Блок №1: Иванов/Иван/2005 (3 поля). Блок №2: Сидоров/Сергей/2003 (3 поля).
  @Test
  void byteOrderMarkCommentsAndCommentLinesBetweenBlocksAreIgnored() {
    String text = "\uFEFF" + """
        # Исправления соревнования: строки с «#» не читаются
        1
        old_values
        # комментарий внутри блока
        Группа = М21
        Фамилия = Иванов
        Имя = Иван
        Год рождения = 2005
        new_values
        Фамилия = Петров
        # комментарий между блоками
                
        2
        old_values
        Группа = М21
        Фамилия = Сидоров
        Имя = Сергей
        Год рождения = 2003
        new_values
        Фамилия = Смирнов
        """;

    List<ParticipantCorrection> corrections = reader.parse(text);

    assertEquals(List.of(1, 2), corrections.stream().map(ParticipantCorrection::number).toList());
    assertEquals(Map.of(CorrectionField.LAST_NAME, "Смирнов"), corrections.get(1).newValues());
  }

  // Пустые строки перед old_values и new_values (и между номером и old_values) не влияют на блок: они пропускаются.
  // Блок №1: группа М21, старые Иванов/Иван/2005, новая фамилия «Петров».
  @Test
  void blankLinesBeforeOldAndNewValuesAreIgnored() {
    String text = """
        1

        old_values
        Группа = М21
        Фамилия = Иванов
        Имя = Иван
        Год рождения = 2005

        new_values
        Фамилия = Петров
        """;

    List<ParticipantCorrection> corrections = reader.parse(text);

    assertEquals(1, corrections.size());
    assertEquals(Map.of(CorrectionField.LAST_NAME, "Иванов", CorrectionField.FIRST_NAME, "Иван",
        CorrectionField.BIRTH_YEAR, "2005"), corrections.get(0).oldValues());
    assertEquals(Map.of(CorrectionField.LAST_NAME, "Петров"), corrections.get(0).newValues());
  }

  // Блоки без пустой строки между ними разделяются строкой с номером: номер — целое число без «=», поэтому
  // строка «2» начинает новый блок. Блок №1: Иванов/Иван/2005 → Петров; блок №2: Сидоров/Сергей/2003 → Смирнов.
  @Test
  void blockStartsAtNumberLineEvenWithoutBlankLineBefore() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        Имя = Иван
        Год рождения = 2005
        new_values
        Фамилия = Петров
        2
        old_values
        Группа = М21
        Фамилия = Сидоров
        Имя = Сергей
        Год рождения = 2003
        new_values
        Фамилия = Смирнов
        """;

    List<ParticipantCorrection> corrections = reader.parse(text);

    assertEquals(List.of(1, 2), corrections.stream().map(ParticipantCorrection::number).toList());
    assertEquals(Map.of(CorrectionField.LAST_NAME, "Смирнов"), corrections.get(1).newValues());
  }

  // Пустое значение «Команда = » означает «команды нет». В old_values пустая команда — тоже значение для поиска,
  // а в new_values — очистка поля. Значения попадают в карты как пустая строка.
  // Старые значения: Иванов, Иван (имя), пустая команда — 3 поля, поэтому блок принимается.
  @Test
  void emptyValueIsKeptAsEmptyStringAndMeansAbsentField() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        Имя = Иван
        Команда =
        new_values
        Команда = Лидер
        Год рождения =
        """;

    ParticipantCorrection correction = reader.parse(text).get(0);

    assertEquals(Map.of(CorrectionField.LAST_NAME, "Иванов", CorrectionField.FIRST_NAME, "Иван",
        CorrectionField.TEAM, ""), correction.oldValues());
    assertEquals(Map.of(CorrectionField.TEAM, "Лидер", CorrectionField.BIRTH_YEAR, ""), correction.newValues());
  }

  // Пустой файл и файл только с комментариями не содержат исправлений: список пустой, ошибки нет.
  @Test
  void emptyTextOrCommentsOnlyGiveNoCorrections() {
    assertEquals(List.of(), reader.parse(""));
    assertEquals(List.of(), reader.parse("# только комментарий\n\n"));
  }

  // Нет строки old_values после номера: блок не разобран, сообщение называет старую строку.
  @Test
  void missingOldValuesHeaderIsRejected() {
    String text = """
        1
        Группа = М21
        new_values
        Фамилия = Петров
        """;

    assertTrue(rejection(text).contains("old_values"), rejection(text));
  }

  // Нет строки new_values: блок не завершён, поэтому ошибка указывает на отсутствующую строку.
  @Test
  void missingNewValuesHeaderIsRejected() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        """;

    assertTrue(rejection(text).contains("нет строки new_values"), rejection(text));
  }

  // Группа не может меняться: она нужна только для поиска участника, поэтому в new_values её указывать нельзя.
  @Test
  void groupInNewValuesIsRejected() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        new_values
        Группа = Ж14
        """;

    assertTrue(rejection(text).contains("группу менять нельзя"), rejection(text));
  }

  // Без группы в old_values нельзя найти участника: сообщение требует её указать.
  @Test
  void missingGroupInOldValuesIsRejected() {
    String text = """
        1
        old_values
        Фамилия = Иванов
        new_values
        Фамилия = Петров
        """;

    assertTrue(rejection(text).contains("в old_values не указана группа"), rejection(text));
  }

  // Поле «Отчество» не входит в список изменяемых полей. Сообщение перечисляет допустимые поля, чтобы их было легко выбрать.
  @Test
  void unknownFieldIsRejectedWithListOfAllowedFields() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        new_values
        Отчество = Иванович
        """;

    String message = rejection(text);

    assertTrue(message.contains("Отчество"), message);
    assertTrue(message.contains("Фамилия, Имя, Год рождения, Команда, Разряд, Результат, Место"), message);
  }

  // Строка без знака «=» не похожа на «поле = значение»: сообщение показывает эту строку.
  @Test
  void lineWithoutEqualsSignIsRejected() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        new_values
        Фамилия Петров
        """;

    String message = rejection(text);

    assertTrue(message.contains("Фамилия Петров"), message);
    assertTrue(message.contains("поле = значение"), message);
  }

  // Номер исправления «А» не целое число: блок не начинается с номера.
  @Test
  void correctionNumberMustBeInteger() {
    String text = """
        А
        old_values
        Группа = М21
        Фамилия = Иванов
        new_values
        Фамилия = Петров
        """;

    assertTrue(rejection(text).contains("номер исправления"), rejection(text));
  }

  // Два блока с номером 1: номер должен быть уникальным, иначе нельзя понять, какое исправление имелось в виду.
  // Каждый блок содержит 3 поля участника (Иванов, Иван, 2005), поэтому ошибка именно о повторе номера.
  @Test
  void duplicateCorrectionNumberIsRejected() {
    String block = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        Имя = Иван
        Год рождения = 2005
        new_values
        Фамилия = Петров
        """;

    assertTrue(rejection(block + "\n" + block).contains("повторяется"), rejection(block + "\n" + block));
  }

  // Поле «Фамилия» указано в old_values дважды: значение для поиска неоднозначно.
  @Test
  void duplicateFieldInOldValuesIsRejected() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        Фамилия = Петров
        new_values
        Имя = Иван
        """;

    assertTrue(rejection(text).contains("указано дважды"), rejection(text));
  }

  // Пустой new_values: исправление ничего не меняет, поэтому его нужно заполнить или удалить.
  // Старые значения здесь полные (3 поля), чтобы проверялось именно отсутствие new_values.
  @Test
  void emptyNewValuesIsRejected() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        Имя = Иван
        Год рождения = 2005
        new_values
        """;

    assertTrue(rejection(text).contains("в new_values нет ни одного изменяемого поля"), rejection(text));
  }

  // Только группа в old_values: такой поиск совпал бы с любым участником группы, поэтому нужно минимум 3 поля участника.
  // Группа в число полей не входит: здесь 0 полей участника, сообщение называет требование и текущее количество.
  @Test
  void oldValuesWithGroupOnlyAreRejected() {
    String text = """
        1
        old_values
        Группа = М21
        new_values
        Фамилия = Петров
        """;

    String message = rejection(text);

    assertTrue(message.contains("не менее 3 полей участника"), message);
    assertTrue(message.contains("сейчас: 0"), message);
  }

  // Corner case: группа «М21», фамилия и имя — это 2 поля участника. Группа в счёт минимума не засчитывается,
  // поэтому блок отклоняется: по двум полям поиск может совпасть с несколькими участниками.
  @Test
  void twoOldFieldsWithGroupAreRejected() {
    String text = """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        Имя = Иван
        new_values
        Фамилия = Петров
        """;

    String message = rejection(text);

    assertTrue(message.contains("не менее 3 полей участника"), message);
    assertTrue(message.contains("сейчас: 2"), message);
  }

  // Группа «Ж30» не существует: сообщение называет неизвестную группу и строку.
  @Test
  void unknownGroupIsRejected() {
    String text = """
        1
        old_values
        Группа = Ж30
        Фамилия = Иванов
        new_values
        Фамилия = Петров
        """;

    String message = rejection(text);

    assertTrue(message.contains("Ж30"), message);
    assertTrue(message.contains("строка 3"), message);
  }

  // В папке соревнования нет файла исправлений: это штатный случай, исправлений нет и ошибки нет.
  @Test
  void folderWithoutCorrectionsFileGivesNoCorrections(@TempDir Path folder) {
    assertEquals(List.of(), reader.readFolder(folder));
  }

  // Файл corrections.txt в папке соревнования читается целиком по UTF-8 (как event_config.txt).
  // Старые значения: Иванов, Иван, 2005 — три поля, поэтому файл принимается.
  @Test
  void folderCorrectionsFileIsRead(@TempDir Path folder) throws Exception {
    Files.writeString(folder.resolve(ParticipantCorrectionsReader.FILE_NAME), """
        1
        old_values
        Группа = М21
        Фамилия = Иванов
        Имя = Иван
        Год рождения = 2005
        new_values
        Фамилия = Петров
        """);

    List<ParticipantCorrection> corrections = reader.readFolder(folder);

    assertEquals(1, corrections.size());
    assertEquals(Map.of(CorrectionField.LAST_NAME, "Петров"), corrections.get(0).newValues());
  }

  private String rejection(String text) {
    return assertThrows(ProtocolException.class, () -> reader.parse(text)).getMessage();
  }
}
