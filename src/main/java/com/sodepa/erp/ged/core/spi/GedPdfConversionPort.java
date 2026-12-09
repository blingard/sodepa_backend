package com.sodepa.erp.ged.core.spi;

/**
 * Port SPI de conversion documentaire vers PDF/A-2b (archivage légal longue durée).
 */
public interface GedPdfConversionPort {

    ConvertedPdf convertToPdfA2b(String filename, String sourceMimeType, byte[] sourceBytes);

    record ConvertedPdf(
            byte[] pdfBytes,
            String pdfFilename,
            boolean pdfaCompliant
    ) {
    }
}
