package ru.fsork.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import ru.fsork.dto.AgeGenderGroup;

/**
 * Читает файл исправлений {@code corrections.txt} из папки соревнования.
 * Файл необязательный: если его нет, исправлений нет.
 *
 * <p>Формат: блоки начинаются строкой с номером; между блоками и строками блока можно оставлять пустые строки.
 * Строка, начинающаяся с «#», — комментарий и игнорируется.
 * Блок состоит из строк:
 * <pre>
 * 1
 *
 * old_values
 * Группа = М21
 * Фамилия = Иванов
 *
 * new_values
 * Фамилия = Петров
 * </pre>
 * Группа обязательна только в old_values и служит для поиска участника; изменяемые поля — только в new_values.
 * В old_values нужно не меньше трёх полей участника (группа в счёт не входит).
 */
class ParticipantCorrectionsReader {

  static final String FILE_NAME = "corrections.txt";

  private static final String BYTE_ORDER_MARK = "\uFEFF";
  private static final String OLD_VALUES = "old_values";
  private static final String NEW_VALUES = "new_values";
  private static final String GROUP_KEY = "Группа";
  private static final Pattern NUMBER = Pattern.compile("\\d{1,9}");

  /**
   * @param folder папка соревнования
   * @return исправления в порядке следования в файле; пустой список, если файла нет
   * @throws ProtocolException если файл не удалось прочитать или он содержит ошибки
   */
  List<ParticipantCorrection> readFolder(Path folder) {
    Path file = folder.resolve(FILE_NAME);
    if (!Files.isRegularFile(file)) {
      return List.of();
    }
    try {
      return parse(Files.readString(file, StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new ProtocolException("Не удалось прочитать файл исправлений «" + FILE_NAME
          + "»: проверьте, что он сохранён в кодировке UTF-8. " + e.getMessage());
    }
  }

  /**
   * @param text содержимое файла исправлений
   * @return исправления в порядке следования в файле
   * @throws ProtocolException с номером строки и текстом ошибки, если формат нарушен
   */
  List<ParticipantCorrection> parse(String text) {
    String content = text.startsWith(BYTE_ORDER_MARK) ? text.substring(BYTE_ORDER_MARK.length()) : text;
    Set<Integer> numbers = new HashSet<>();
    List<ParticipantCorrection> corrections = new ArrayList<>();
    for (List<NumberedLine> block : blocksOf(content)) {
      ParticipantCorrection correction = parseBlock(block);
      if (!numbers.add(correction.number())) {
        throw error(block.get(0), "номер исправления " + correction.number() + " повторяется");
      }
      corrections.add(correction);
    }
    return corrections;
  }

  // Комментарии и пустые строки не разрывают блок; блок начинается строкой из одного номера (без «=»).
  private static List<List<NumberedLine>> blocksOf(String content) {
    String[] lines = content.split("\\R", -1);
    List<List<NumberedLine>> blocks = new ArrayList<>();
    List<NumberedLine> current = new ArrayList<>();
    for (int index = 0; index < lines.length; index++) {
      String text = lines[index].strip();
      if (text.startsWith("#") || text.isEmpty()) {
        continue;
      }
      if (NUMBER.matcher(text).matches() && !current.isEmpty()) {
        blocks.add(current);
        current = new ArrayList<>();
      }
      current.add(new NumberedLine(index + 1, text));
    }
    if (!current.isEmpty()) {
      blocks.add(current);
    }
    return blocks;
  }

  private static ParticipantCorrection parseBlock(List<NumberedLine> block) {
    NumberedLine numberLine = block.get(0);
    int number = numberOf(numberLine);
    if (block.size() < 2 || !OLD_VALUES.equalsIgnoreCase(block.get(1).text())) {
      NumberedLine next = block.size() > 1 ? block.get(1) : numberLine;
      throw error(next, "после номера должна идти строка " + OLD_VALUES);
    }
    int newValuesIndex = indexOfNewValues(block);
    if (newValuesIndex < 0) {
      throw error(block.get(block.size() - 1), "в блоке нет строки " + NEW_VALUES);
    }
    NumberedLine newValuesLine = block.get(newValuesIndex);
    Map<CorrectionField, String> oldValues = new LinkedHashMap<>();
    AgeGenderGroup group = parseOldValues(block.subList(2, newValuesIndex), oldValues, newValuesLine);
    Map<CorrectionField, String> newValues = parseNewValues(block.subList(newValuesIndex + 1, block.size()),
        newValuesLine);
    if (oldValues.size() < ParticipantCorrection.MIN_MATCHING_OLD_VALUES) {
      throw error(newValuesLine, "в old_values нужно указать не менее " + ParticipantCorrection.MIN_MATCHING_OLD_VALUES
          + " полей участника, кроме группы (сейчас: " + oldValues.size() + ")");
    }
    return new ParticipantCorrection(number, group, oldValues, newValues);
  }

  private static int numberOf(NumberedLine line) {
    if (!NUMBER.matcher(line.text()).matches()) {
      throw error(line, "номер исправления должен быть целым числом");
    }
    return Integer.parseInt(line.text());
  }

  private static int indexOfNewValues(List<NumberedLine> block) {
    for (int index = 2; index < block.size(); index++) {
      if (NEW_VALUES.equalsIgnoreCase(block.get(index).text())) {
        return index;
      }
    }
    return -1;
  }

  private static AgeGenderGroup parseOldValues(List<NumberedLine> lines, Map<CorrectionField, String> values,
      NumberedLine newValuesLine) {
    AgeGenderGroup group = null;
    for (NumberedLine line : lines) {
      KeyValue pair = keyValueOf(line);
      if (GROUP_KEY.equalsIgnoreCase(pair.key())) {
        if (group != null) {
          throw error(line, "группа указана дважды");
        }
        group = groupOf(line, pair.value());
      } else {
        CorrectionField field = fieldOf(line, pair.key());
        if (values.put(field, pair.value()) != null) {
          throw error(line, "поле «" + field.title() + "» указано дважды");
        }
      }
    }
    if (group == null) {
      throw error(newValuesLine, "в old_values не указана группа: добавьте строку «" + GROUP_KEY + " = М21»");
    }
    return group;
  }

  private static Map<CorrectionField, String> parseNewValues(List<NumberedLine> lines, NumberedLine newValuesLine) {
    Map<CorrectionField, String> values = new LinkedHashMap<>();
    for (NumberedLine line : lines) {
      KeyValue pair = keyValueOf(line);
      if (GROUP_KEY.equalsIgnoreCase(pair.key())) {
        throw error(line, "группу менять нельзя: группа нужна только в old_values для поиска участника");
      }
      CorrectionField field = fieldOf(line, pair.key());
      if (values.put(field, pair.value()) != null) {
        throw error(line, "поле «" + field.title() + "» указано дважды");
      }
    }
    if (values.isEmpty()) {
      throw error(newValuesLine, "в new_values нет ни одного изменяемого поля");
    }
    return values;
  }

  private static KeyValue keyValueOf(NumberedLine line) {
    int separator = line.text().indexOf('=');
    if (separator < 0) {
      throw error(line, "ожидается строка вида «поле = значение»");
    }
    String key = line.text().substring(0, separator).strip();
    if (key.isEmpty()) {
      throw error(line, "не указано название поля перед знаком «=»");
    }
    return new KeyValue(key, line.text().substring(separator + 1).strip());
  }

  private static CorrectionField fieldOf(NumberedLine line, String key) {
    return CorrectionField.ofTitle(key).orElseThrow(() -> error(line,
        "неизвестное поле «" + key + "», допустимы: " + CorrectionField.titles()));
  }

  private static AgeGenderGroup groupOf(NumberedLine line, String label) {
    try {
      return AgeGenderGroup.ofLabel(label);
    } catch (IllegalArgumentException e) {
      throw error(line, "неизвестная возрастная группа «" + label + "»");
    }
  }

  private static ProtocolException error(NumberedLine line, String reason) {
    return new ProtocolException("Ошибка в файле исправлений «" + FILE_NAME + "», строка " + line.number() + ": "
        + reason + ". Текст строки: «" + line.text() + "»");
  }

  private record NumberedLine(int number, String text) {
  }

  private record KeyValue(String key, String value) {
  }
}
