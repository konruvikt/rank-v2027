package ru.fsork.dto;

import java.util.Objects;

/**
 * Старт в папке соревнований года: имя папки (начинается с даты ГГГГММДД_) и путь к PDF-протоколу
 * относительно каталога ресурсов.
 */
public record SeasonStart(String folderName, String protocolPath) {

  public SeasonStart {
    Objects.requireNonNull(folderName, "Имя папки старта не указано");
    Objects.requireNonNull(protocolPath, "Путь к протоколу не указан");
  }
}
