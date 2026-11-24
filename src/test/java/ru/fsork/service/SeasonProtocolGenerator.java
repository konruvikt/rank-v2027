package ru.fsork.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import ru.fsork.dto.AgeGroup;
import ru.fsork.dto.Competition;
import ru.fsork.dto.CompetitionLevel;
import ru.fsork.dto.CompetitionProtocol;
import ru.fsork.dto.GroupResults;
import ru.fsork.dto.ParticipantResult;
import ru.fsork.dto.ParticipantStatus;
import ru.fsork.dto.RatingEntry;
import ru.fsork.dto.RatingSeries;
import ru.fsork.dto.RatingSheets;
import ru.fsork.dto.StartType;

// Генератор правдоподобных протоколов одного зачёта: группа М18, 12 спортсменов с постоянным уровнем подготовки.
// Время участника = 600 с + постоянная разница уровня (40 + 12 × i с) + гауссов шум (σ = 8 с).
// Каждый спортсмен стартует с вероятностью 85%, остальные — не стартовали (DNS).
final class SeasonProtocolGenerator {

  private static final int ATHLETES = 12;
  private static final int BIRTH_YEAR = 2008;
  private static final long BASE_SECONDS = 600;
  private static final long LEVEL_STEP_SECONDS = 12;
  private static final long LEVEL_OFFSET_SECONDS = 40;
  private static final double NOISE_SIGMA_SECONDS = 8;
  private static final double START_PROBABILITY = 0.85;
  private static final BigDecimal INITIAL_RANK = new BigDecimal("100");

  private final Random random;

  SeasonProtocolGenerator(long seed) {
    this.random = new Random(seed);
  }

  // Начальный рейтинг: все спортсмены с ТР 100, как у стартового листа зачёта.
  RatingSheets initialRating() {
    List<RatingEntry> entries = new ArrayList<>();
    for (int i = 0; i < ATHLETES; i++) {
      entries.add(new RatingEntry(athleteId(i), "Имя", "Фамилия" + i, BIRTH_YEAR, "Команда", AgeGroup.M18,
          INITIAL_RANK));
    }
    return RatingSheets.of(RatingSeries.FOREST, entries);
  }

  CompetitionProtocol nextStart(LocalDate date) {
    List<Integer> starters = new ArrayList<>();
    List<ParticipantResult> participants = new ArrayList<>();
    for (int i = 0; i < ATHLETES; i++) {
      if (random.nextDouble() < START_PROBABILITY) {
        starters.add(i);
      } else {
        participants.add(new ParticipantResult(athleteId(i), "Имя", "Фамилия" + i, BIRTH_YEAR, "Команда",
            ParticipantStatus.DID_NOT_START, null, null));
      }
    }
    participants.addAll(0, finishersByPlace(starters));

    Competition competition = new Competition("Старт " + date, date, StartType.SEPARATE, RatingSeries.FOREST,
        CompetitionLevel.KARELIA_CHAMPIONSHIP);
    return new CompetitionProtocol(competition, List.of(new GroupResults(AgeGroup.M18, participants)));
  }

  private List<ParticipantResult> finishersByPlace(List<Integer> starters) {
    List<long[]> results = new ArrayList<>();
    for (int athlete : starters) {
      results.add(new long[] {athlete, secondsFor(athlete)});
    }
    results.sort(Comparator.comparingLong(result -> result[1]));
    List<ParticipantResult> finishers = new ArrayList<>();
    for (int place = 1; place <= results.size(); place++) {
      long[] result = results.get(place - 1);
      int athlete = (int) result[0];
      finishers.add(new ParticipantResult(athleteId(athlete), "Имя", "Фамилия" + athlete, BIRTH_YEAR, "Команда",
          ParticipantStatus.FINISHED, place, Duration.ofSeconds(result[1])));
    }
    return finishers;
  }

  private long secondsFor(int athlete) {
    double noise = random.nextGaussian() * NOISE_SIGMA_SECONDS;
    return Math.round(BASE_SECONDS + LEVEL_OFFSET_SECONDS + LEVEL_STEP_SECONDS * athlete + noise);
  }
  private static String athleteId(int athlete) {
    return "athlete-" + athlete;
  }
}
