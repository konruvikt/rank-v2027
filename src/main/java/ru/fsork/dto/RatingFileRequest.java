package ru.fsork.dto;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Данные для записи Excel-файла ранга: текущий и предыдущий ранг зачёта, папка соревнования, файлы для метаданных,
 * сообщения о проигнорированных результатах протокола и старты окна с коэффициентами.
 *
 * @param ratingSheets         текущий ранг зачёта с уже рассчитанными рангами
 * @param previousRatingSheets предыдущий ранг того же зачёта; пустой, если ранг первый
 * @param targetDirectory      папка соревнования, в которую записывается файл
 * @param previousRatingFile   файл предыдущего ранга, {@code null}, если ранг первый
 * @param protocolFile         файл протокола, по которому рассчитан ранг
 * @param ignoredResults       сообщения о проигнорированных результатах протокола; пишутся на лист «Метаданные»
 * @param windowStarts         старты окна от текущего к самому старому с коэффициентами (число стартов в зачёте)
 * @param parameters           общие параметры соревнования (формулы и коэффициенты); пишутся на лист «Метаданные»
 * @param groupAverageSportRanks средний балл разрядов каждой группы старта; пишется в колонку «Средний разряд группы»
 * @param appliedCorrections   описания применённых исправлений из файла {@code corrections.txt}; пишутся на лист «Метаданные»
 */
public record RatingFileRequest(
    RatingSheets ratingSheets,
    RatingSheets previousRatingSheets,
    Path targetDirectory,
    Path previousRatingFile,
    Path protocolFile,
    List<String> ignoredResults,
    List<WindowStart> windowStarts,
    List<RatingMetadata> parameters,
    Map<AgeGenderGroup, BigDecimal> groupAverageSportRanks,
    List<String> appliedCorrections) {

  public RatingFileRequest {
    Objects.requireNonNull(ratingSheets, "Ранг зачёта не указан");
    Objects.requireNonNull(previousRatingSheets, "Предыдущий ранг не указан");
    Objects.requireNonNull(targetDirectory, "Директория для файлов ранга не указана");
    Objects.requireNonNull(protocolFile, "Файл протокола не указан");
    Objects.requireNonNull(ignoredResults, "Список проигнорированных результатов не указан");
    Objects.requireNonNull(windowStarts, "Старты окна не указаны");
    Objects.requireNonNull(parameters, "Общие параметры соревнования не указаны");
    Objects.requireNonNull(groupAverageSportRanks, "Средние баллы разрядов групп не указаны");
    Objects.requireNonNull(appliedCorrections, "Список применённых исправлений не указан");
    ignoredResults = List.copyOf(ignoredResults);
    windowStarts = List.copyOf(windowStarts);
    parameters = List.copyOf(parameters);
    groupAverageSportRanks = Map.copyOf(groupAverageSportRanks);
    appliedCorrections = List.copyOf(appliedCorrections);
  }

  public RatingFileRequest(RatingSheets ratingSheets, RatingSheets previousRatingSheets, Path targetDirectory,
      Path previousRatingFile, Path protocolFile, List<String> ignoredResults, List<WindowStart> windowStarts,
      List<RatingMetadata> parameters, Map<AgeGenderGroup, BigDecimal> groupAverageSportRanks) {
    this(ratingSheets, previousRatingSheets, targetDirectory, previousRatingFile, protocolFile, ignoredResults,
        windowStarts, parameters, groupAverageSportRanks, List.of());
  }

  public RatingFileRequest(RatingSheets ratingSheets, RatingSheets previousRatingSheets, Path targetDirectory,
      Path previousRatingFile, Path protocolFile, List<String> ignoredResults, List<WindowStart> windowStarts,
      List<RatingMetadata> parameters) {
    this(ratingSheets, previousRatingSheets, targetDirectory, previousRatingFile, protocolFile, ignoredResults,
        windowStarts, parameters, Map.of());
  }

  public RatingFileRequest(RatingSheets ratingSheets, RatingSheets previousRatingSheets, Path targetDirectory,
      Path previousRatingFile, Path protocolFile, List<String> ignoredResults, List<WindowStart> windowStarts) {
    this(ratingSheets, previousRatingSheets, targetDirectory, previousRatingFile, protocolFile, ignoredResults,
        windowStarts, List.of());
  }

  public RatingFileRequest(RatingSheets ratingSheets, RatingSheets previousRatingSheets, Path targetDirectory,
      Path previousRatingFile, Path protocolFile, List<String> ignoredResults) {
    this(ratingSheets, previousRatingSheets, targetDirectory, previousRatingFile, protocolFile, ignoredResults,
        List.of());
  }

  public RatingFileRequest(RatingSheets ratingSheets, RatingSheets previousRatingSheets, Path targetDirectory,
      Path previousRatingFile, Path protocolFile) {
    this(ratingSheets, previousRatingSheets, targetDirectory, previousRatingFile, protocolFile, List.of(), List.of());
  }
}
