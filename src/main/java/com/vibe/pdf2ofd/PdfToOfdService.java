package com.vibe.pdf2ofd;

import org.ofdrw.converter.ofdconverter.PDFConverter;

import java.nio.file.Path;

public class PdfToOfdService {
  public static void convert(Path pdfPath, Path ofdPath) throws Exception {
    try (PDFConverter converter = new PDFConverter(ofdPath)) {
      converter.convert(pdfPath);
    }
  }
}

