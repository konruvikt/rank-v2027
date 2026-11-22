package ru.fsork.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProtocolFormatDetectorTest {

  private static final String BIRTH_YEAR_HEADER = "п/п Фамилия, Имя Г.р Разр. Команда Номер Результат Место Отст. Очки";
  private static final String BIRTH_DATE_HEADER = "п/п Фамилия, Имя, Отчество Дата рожд. Разр. Команда Номер Результат Место";

  private final ProtocolFormatDetector detector = new ProtocolFormatDetector();

  // В старом формате таблица содержит колонку «Г.р» (год рождения), в новом — «Фамилия, Имя, Отчество Дата рожд.».
  // Строка заголовка таблицы однозначно задаёт формат, поэтому детектор выбирает класс по ней.
  @Test
  void birthYearTableHeaderSelectsBirthYearFormat() {
    ProtocolFormat format = detector.detect("test.pdf", "Ж10RR\n" + BIRTH_YEAR_HEADER + "\n");

    assertInstanceOf(BirthYearProtocolFormat.class, format);
  }

  // Заголовок «Фамилия, Имя, Отчество Дата рожд.» относится к формату с датой рождения, например 20260920.pdf.
  @Test
  void birthDateTableHeaderSelectsBirthDateFormat() {
    ProtocolFormat format = detector.detect("test.pdf", "ДЕВОЧКИ (до 11 лет) 8 кп\n" + BIRTH_DATE_HEADER + "\n");

    assertInstanceOf(BirthDateProtocolFormat.class, format);
  }

  // Текст без заголовка таблицы не относится ни к одному известному формату: ошибка с именем файла на русском языке.
  @Test
  void textWithoutKnownTableHeaderIsRejectedWithRussianMessage() {
    ProtocolException exception = assertThrows(ProtocolException.class,
        () -> detector.detect("test.pdf", "Онежская весна 2026\nЖ10RR\n"));

    assertTrue(exception.getMessage().contains("Не удалось определить формат протокола"), exception.getMessage());
    assertTrue(exception.getMessage().contains("test.pdf"), exception.getMessage());
  }

  // Если текст подходит под несколько форматов, выбирается первый в списке регистрации.
  // Заглушки с маркерами «А» и «Б» обе подходят к тексту с обоими маркерами — побеждает «А».
  @Test
  void firstMatchingFormatInRegistrationOrderWins() {
    ProtocolFormat first = new StubFormat("МАРКЕР-А");
    ProtocolFormat second = new StubFormat("МАРКЕР-Б");
    ProtocolFormatDetector customDetector = new ProtocolFormatDetector(List.of(first, second));

    ProtocolFormat format = customDetector.detect("test.pdf", "МАРКЕР-А\nМАРКЕР-Б\n");

    assertSame(first, format);
  }

  // Заглушка формата: строка считается заголовком таблицы, если содержит маркер.
  private record StubFormat(String marker) implements ProtocolFormat {

    @Override
    public boolean isTableHeader(String line) {
      return line.contains(marker);
    }

    @Override
    public ProtocolLine parseLine(String line) {
      return new ProtocolLine.Unrecognized();
    }
  }
}
