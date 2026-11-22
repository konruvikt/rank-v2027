package ru.fsork.dto;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Данные для записи Excel-файла ранга: текущий и предыдущий ранг зачёта, папка соревнования и файлы для метаданных.
 *
 * @param ratingSheets         текущий ранг зачёта с уже рассчитанными рангами
 * @param previousRatingSheets предыдущий ранг того же зачёта; пустой, если ранг первый
 * @param targetDirectory      папка соревнования, в которую записывается файл
 * @param previousRatingFile   файл предыдущего ранга, {@code null}, если ранг первый
 * @param protocolFile         файл протокола, по которому рассчитан ранг
 */
public record RatingFileRequest(
    RatingSheets ratingSheets,
    RatingSheets previousRatingSheets,
    Path targetDirectory,
    Path previousRatingFile,
    Path protocolFile) {

  public RatingFileRequest {
    Objects.requireNonNull(ratingSheets, "Ранг зачёта не указан");
    Objects.requireNonNull(previousRatingSheets, "Предыдущий ранг не указан");
    Objects.requireNonNull(targetDirectory, "Директория для файлов ранга не указана");
    Objects.requireNonNull(protocolFile, "Файл протокола не указан");
  }
}
