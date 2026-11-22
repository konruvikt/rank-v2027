package ru.fsork.service;

/**
 * Ошибка чтения или разбора протокола соревнования.
 * Сообщение написано на русском языке и пригодно для вывода пользователю.
 */
public class ProtocolException extends RuntimeException {

  public ProtocolException(String message) {
    super(message);
  }

  public ProtocolException(String fileName, int lineNumber, String line, String reason) {
    super("Ошибка в протоколе «" + fileName + "», строка " + lineNumber + ": " + reason
        + ". Текст строки: «" + line + "»");
  }
}
