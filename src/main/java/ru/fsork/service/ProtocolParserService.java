package ru.fsork.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ru.fsork.dto.Competition;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.StartType;

/**
 * Чтение PDF-протокола соревнования с диска и преобразование его в {@link CompetitionProtocol}.
 * Протокол лежит в папке соревнования, например {@code FOREST/2026/20260502_Онежская_весна_классика/},
 * а имя файла имеет вид «ГГГГММДД название.pdf».
 */
public class ProtocolParserService {

  // «20260502 Онежская весна классика.pdf»: дата ГГГГММДД из 8 цифр в начале, остальное — название до расширения .pdf.
  // Разделитель между датой и названием (пробел, «_» и т.п.) не важен и в название не попадает.
  private static final Pattern FILE_NAME = Pattern.compile("(?<date>\\d{8})(?<rest>.*)\\.pdf");
  private static final Pattern LEADING_SEPARATORS = Pattern.compile("^[\\s_\\-]+");

  private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

  private static final PdfTextExtractor TEXT_EXTRACTOR = new PdfTextExtractor();

  private final Function<String, String> textSource;
  private final ProtocolTextParser textParser = new ProtocolTextParser();
  private final ParticipantCorrectionsReader correctionsReader = new ParticipantCorrectionsReader();

  public ProtocolParserService() {
    this(ProtocolParserService::readPdfText);
  }

  // Источник текста передаётся извне, чтобы тесты разбирали синтетический протокол, а не файлы из ресурсов.
  ProtocolParserService(Function<String, String> textSource) {
    this.textSource = Objects.requireNonNull(textSource, "Источник текста протокола не указан");
  }

  /**
   * Читает протокол с диска и разбирает его вместе с файлом исправлений {@code corrections.txt} из той же папки,
   * если он есть.
   * Название и дата соревнования берутся из имени файла, остальные параметры передаёт вызывающий код.
   *
   * @param filePath  путь к PDF-файлу, например
   *                  «FOREST/2026/20260502_Онежская_весна_классика/20260502 Онежская весна классика.pdf»
   * @param level     уровень соревнования
   * @param series    серия ранга
   * @param startType   тип старта
   * @param ratingSheets ранг того же зачёта, по листам мужчин и женщин участникам присваиваются id
   * @return протокол с группами, участниками и описаниями применённых исправлений
   * @throws ProtocolException если имя файла некорректно, файл не найден, его не удалось разобрать
   *                           или файл исправлений содержит ошибки
   */
  public CompetitionProtocol parse(String filePath, CompetitionLevel level, RatingSeries series, StartType startType,
      RatingSheets ratingSheets) {
    Competition competition = competitionOf(filePath, level, series, startType);
    String text = textSource.apply(filePath);
    List<ParticipantCorrection> corrections = correctionsReader.readFolder(
        Path.of(filePath).toAbsolutePath().getParent());
    ProtocolTextParser.ParseResult parsed = textParser.parse(filePath, text, competition.date().getYear(),
        ratingSheets, corrections);
    return new CompetitionProtocol(competition, parsed.groups(), parsed.ignoredResults(),
        parsed.appliedCorrections());
  }

  private static Competition competitionOf(String filePath, CompetitionLevel level, RatingSeries series,
      StartType startType) {
    String fileName = fileNameOf(filePath);
    Matcher matcher = FILE_NAME.matcher(fileName);
    if (!matcher.matches()) {
      throw new ProtocolException("Имя файла протокола «" + fileName
          + "» должно начинаться с даты ГГГГММДД и заканчиваться на .pdf, например «20260502 Онежская весна классика.pdf»");
    }
    LocalDate date = dateOf(matcher.group("date"), fileName);
    String name = LEADING_SEPARATORS.matcher(matcher.group("rest")).replaceFirst("");
    return new Competition(name, date, startType, series, level);
  }

  private static String fileNameOf(String filePath) {
    return filePath.substring(Math.max(filePath.lastIndexOf('/'), filePath.lastIndexOf('\\')) + 1);
  }

  private static LocalDate dateOf(String text, String fileName) {
    try {
      return LocalDate.parse(text, DATE_FORMAT);
    } catch (DateTimeParseException e) {
      throw new ProtocolException("В имени файла «" + fileName + "» некорректная дата «" + text
          + "»: ожидается ГГГГММДД");
    }
  }

  private static String readPdfText(String filePath) {
    Path file = Path.of(filePath);
    if (!Files.isRegularFile(file)) {
      throw new ProtocolException("Файл протокола «" + filePath + "» не найден");
    }
    try (InputStream pdf = Files.newInputStream(file)) {
      return TEXT_EXTRACTOR.extract(pdf);
    } catch (IOException e) {
      throw new ProtocolException("Не удалось прочитать PDF-файл протокола «" + filePath + "»: "
          + e.getMessage());
    }
  }
}

