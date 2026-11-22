package ru.fsork.service;

import java.io.IOException;
import java.io.InputStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * Извлечение текста из PDF-протокола.
 */
class PdfTextExtractor {

  /**
   * Возвращает текст всего документа, строки разделены переводом строки.
   * setSortByPosition(true) упорядочивает текст по координатам на странице,
   * поэтому ячейки одной строки таблицы остаются вместе в порядке слева направо.
   */
  String extract(InputStream pdf) throws IOException {
    try (PDDocument document = Loader.loadPDF(pdf.readAllBytes())) {
      PDFTextStripper stripper = new PDFTextStripper();
      stripper.setSortByPosition(true);
      return stripper.getText(document);
    }
  }
}
