package ru.fsork.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ru.fsork.dto.Competition;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.StartType;

/**
 * Чтение PDF-протокола соревнования из ресурсов и преобразование его в {@link CompetitionProtocol}.
 * Протоколы лежат в {@code src/main/resources/protocols/}, имя файла имеет вид «ГГГГММДД название.pdf».
 */
public class ProtocolParserService {

  private static final String PROTOCOLS_DIRECTORY = "protocols/";

  // «20260502 Онежская весна классика.pdf»: дата ГГГГММДД из 8 цифр, затем название до расширения .pdf.
  private static final Pattern FILE_NAME = Pattern.compile("(?<date>\\d{8}) (?<name>.+)\\.pdf");

  private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

  private final PdfTextExtractor textExtractor = new PdfTextExtractor();
  private final ProtocolTextParser textParser = new ProtocolTextParser();

  /**
   * Читает протокол из ресурсов и разбирает его.
   * Название и дата соревнования берутся из имени файла, остальные параметры передаёт вызывающий код.
   *
   * @param fileName  имя PDF-файла в каталоге protocols, например «20260502 Онежская весна классика.pdf»
   * @param level     уровень соревнования
   * @param series    серия рейтинга
   * @param startType тип старта
   * @return протокол с группами и участниками
   * @throws ProtocolException если имя файла некорректно, файл не найден или его не удалось разобрать
   */
  public CompetitionProtocol parse(String fileName, CompetitionLevel level, RatingSeries series, StartType startType) {
    Competition competition = competitionOf(fileName, level, series, startType);
    String text = readText(fileName);
    List<GroupResults> groups = textParser.parse(fileName, text);
    return new CompetitionProtocol(competition, groups);
  }

  private static Competition competitionOf(String fileName, CompetitionLevel level, RatingSeries series,
      StartType startType) {
    Matcher matcher = FILE_NAME.matcher(fileName);
    if (!matcher.matches()) {
      throw new ProtocolException("Имя файла протокола «" + fileName
          + "» должно иметь вид «ГГГГММДД название.pdf», например «20260502 Онежская весна классика.pdf»");
    }
    LocalDate date = dateOf(matcher.group("date"), fileName);
    return new Competition(matcher.group("name"), date, startType, series, level);
  }

  private static LocalDate dateOf(String text, String fileName) {
    try {
      return LocalDate.parse(text, DATE_FORMAT);
    } catch (DateTimeParseException e) {
      throw new ProtocolException("В имени файла «" + fileName + "» некорректная дата «" + text
          + "»: ожидается ГГГГММДД");
    }
  }

  private String readText(String fileName) {
    String resourcePath = PROTOCOLS_DIRECTORY + fileName;
    try (InputStream pdf = ProtocolParserService.class.getClassLoader().getResourceAsStream(resourcePath)) {
      if (pdf == null) {
        throw new ProtocolException("Файл протокола «" + fileName
            + "» не найден в ресурсах (ожидался путь " + resourcePath + ")");
      }
      return textExtractor.extract(pdf);
    } catch (IOException e) {
      throw new ProtocolException("Не удалось прочитать PDF-файл протокола «" + fileName + "»: "
          + e.getMessage());
    }
  }
}
