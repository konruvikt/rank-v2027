package ru.fsork;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import ru.fsork.dto.CalculationMode;
import ru.fsork.dto.YearSequenceParams;
import ru.fsork.service.RatingCalculationInputReader;
import ru.fsork.service.RatingCalculationService;
import ru.fsork.service.RatingSequenceService;

public class App {

  static void main() {
    // Apache POI подтягивает log4j-api без провайдера и выводит предупреждение в консоль.
    System.setProperty("log4j2.statusLoggerLevel", "OFF");
    System.setProperty("java.util.logging.SimpleFormatter.format", "%5$s%n");
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
    RatingCalculationInputReader input = new RatingCalculationInputReader(in, System.out);
    try {
      if (input.readMode() == CalculationMode.YEAR_SEQUENCE) {
        YearSequenceParams params = input.readYearSequence();
        new RatingSequenceService().calculate(params, input::readStartSettings);
      } else {
        new RatingCalculationService().calculate(input.read());
      }
    } catch (RuntimeException e) {
      System.err.println("Ошибка: " + Objects.requireNonNullElse(e.getMessage(), e.getClass().getSimpleName()));
      System.exit(1);
    }
  }
}
