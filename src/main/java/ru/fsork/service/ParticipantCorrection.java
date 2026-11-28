package ru.fsork.service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import ru.fsork.dto.AgeGenderGroup;

/**
 * Одно исправление из файла {@code corrections.txt}.
 *
 * @param number    номер исправления из файла, для сообщений
 * @param group     группа участника; по ней ищется строка, сама группа не меняется
 * @param oldValues значения, по которым ищется участник (порядок полей сохраняется)
 * @param newValues значения, которые нужно записать вместо найденных (порядок полей сохраняется)
 */
record ParticipantCorrection(int number, AgeGenderGroup group, Map<CorrectionField, String> oldValues,
    Map<CorrectionField, String> newValues) {

  static final int MIN_MATCHING_OLD_VALUES = 3;

  ParticipantCorrection {
    Objects.requireNonNull(group, "Группа исправления не указана");
    oldValues = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(oldValues,
        "Старые значения исправления не указаны")));
    newValues = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(newValues,
        "Новые значения исправления не указаны")));
  }
}
