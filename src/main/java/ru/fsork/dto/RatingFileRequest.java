package ru.fsork.dto;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Данные для записи Excel-файла ранга: текущий и предыдущий ранг зачёта, папка соревнования, файлы для метаданных
 * и сообщения о проигнорированных результатах протокола.
 *
 * @param ratingSheets         текущий ранг зачёта с уже рассчитанными рангами
 * @param previousRatingSheets предыдущий ранг того же зачёта; пустой, если ранг первый
 * @param targetDirectory      папка соревнования, в которую записывается файл
 * @param previousRatingFile   файл предыдущего ранга, {@code null}, если ранг первый
 * @param protocolFile         файл протокола, по которому рассчитан ранг
 * @param ignoredResults       сообщения о проигнорированных результатах протокола; пишутся на лист «Метаданные»
 */
public record RatingFileRequest(
    RatingSheets ratingSheets,
    RatingSheets previousRatingSheets,
    Path targetDirectory,
    Path previousRatingFile,
    Path protocolFile,
    List<String> ignoredResults) {

  public RatingFileRequest {
    Objects.requireNonNull(ratingSheets, "Ранг зачёта не указан");
    Objects.requireNonNull(previousRatingSheets, "Предыдущий ранг не указан");
    Objects.requireNonNull(targetDirectory, "Директория для файлов ранга не указана");
    Objects.requireNonNull(protocolFile, "Файл протокола не указан");
    Objects.requireNonNull(ignoredResults, "Список проигнорированных результатов не указан");
    ignoredResults = List.copyOf(ignoredResults);
  }

  public RatingFileRequest(RatingSheets ratingSheets, RatingSheets previousRatingSheets, Path targetDirectory,
      Path previousRatingFile, Path protocolFile) {
    this(ratingSheets, previousRatingSheets, targetDirectory, previousRatingFile, protocolFile, List.of());
  }
}
