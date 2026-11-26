package ru.fsork.service;

import ru.fsork.dto.AgeGenderGroup;
import ru.fsork.dto.ParticipantResult;

/**
 * Результат распознавания одной строки протокола. Строка относится к одному из видов:
 * заголовок группы, заголовок открытого класса, строка участника, служебная строка или нераспознанная строка.
 */
sealed interface ProtocolLine {

  /** Заголовок возрастной группы, например «Ж10RR» или «ДЕВОЧКИ (до 11 лет)». */
  record GroupHeader(AgeGenderGroup group) implements ProtocolLine {
  }

  /** Заголовок открытого класса: строки после него в ранг не входят. */
  record OpenClassHeader() implements ProtocolLine {
  }

  /** Строка участника с результатом. */
  record Participant(ParticipantResult result) implements ProtocolLine {
  }

  /** Служебная строка (шапка и подвал страницы, заголовок колонок), которую пропускаем. */
  record ServiceLine() implements ProtocolLine {
  }

  /** Строка, которую формат не распознал. Внутри группы это ошибка протокола. */
  record Unrecognized() implements ProtocolLine {
  }
}
