package ru.fsork.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.EventConfig;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.StartType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventConfigReaderTest {

  @TempDir
  Path tempDir;

  private final EventConfigReader reader = new EventConfigReader();

  // Три обязательных параметра старта читаются из файла: серия FOREST, уровень ONEGO_SPRING, тип SEPARATE.
  @Test
  void readsSeriesLevelAndStartTypeFromFile() throws IOException {
    Path eventFolder = eventFolderWith("""
        series=FOREST
        level=ONEGO_SPRING
        startType=SEPARATE
        """);

    EventConfig config = reader.read(eventFolder);

    assertEquals(new EventConfig(RatingSeries.FOREST, CompetitionLevel.ONEGO_SPRING, StartType.SEPARATE), config);
  }

  // Комментарии (строки с #), пустые строки и пробелы вокруг «=» игнорируются.
  @Test
  void commentsBlankLinesAndSpacesAreIgnored() throws IOException {
    Path eventFolder = eventFolderWith("""
        # Параметры старта
        
          series = PARK
        level=KARELIA_CLUB_CUP   
        startType=MASS
        """);

    EventConfig config = reader.read(eventFolder);

    assertEquals(new EventConfig(RatingSeries.PARK, CompetitionLevel.KARELIA_CLUB_CUP, StartType.MASS), config);
  }

  // Отсутствие файла даёт понятную ошибку с его именем.
  @Test
  void missingFileIsReportedWithRussianMessage() {
    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> reader.read(tempDir));

    assertTrue(exception.getMessage().contains("event_config.txt"), exception.getMessage());
  }

  // Отсутствие одного из ключей называет этот ключ.
  @Test
  void missingKeyIsNamedInMessage() throws IOException {
    Path eventFolder = eventFolderWith("""
        series=FOREST
        startType=SEPARATE
        """);

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> reader.read(eventFolder));

    assertTrue(exception.getMessage().contains("level"), exception.getMessage());
  }

  // Неизвестное значение отклоняется; сообщение перечисляет допустимые значения.
  @Test
  void unknownValueListsAllowedValues() throws IOException {
    Path eventFolder = eventFolderWith("""
        series=PARKK
        level=ONEGO_SPRING
        startType=SEPARATE
        """);

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> reader.read(eventFolder));

    assertTrue(exception.getMessage().contains("PARKK"), exception.getMessage());
    assertTrue(exception.getMessage().contains("FOREST, PARK, WINTER"), exception.getMessage());
  }

  // Строка без знака «=» не может быть разобрана как параметр.
  @Test
  void lineWithoutEqualsSignIsRejected() throws IOException {
    Path eventFolder = eventFolderWith("""
        series FOREST
        level=ONEGO_SPRING
        startType=SEPARATE
        """);

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
        () -> reader.read(eventFolder));

    assertTrue(exception.getMessage().contains("ключ=значение"), exception.getMessage());
  }

  private Path eventFolderWith(String content) throws IOException {
    Path eventFolder = Files.createDirectories(tempDir.resolve("20260502_Онежская_весна"));
    Files.writeString(eventFolder.resolve("event_config.txt"), content, StandardCharsets.UTF_8);
    return eventFolder;
  }
}
