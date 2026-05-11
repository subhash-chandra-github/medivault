package com.medivault.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

/**
 * PdfProcessingService
 *
 * Converts the first page of a PDF into a base64-encoded PNG
 * so it can be passed to Claude's vision API as an image.
 *
 * Why render to image instead of extracting text?
 * ─ Lab reports often use complex table layouts that text-extract poorly.
 * ─ Scanned PDFs contain no extractable text at all.
 * ─ Sending the rendered image to Claude's vision model yields
 *   better extraction accuracy for structured medical tables.
 */
@Slf4j
@Service
public class PdfProcessingService {

    /** DPI for PDF → image rendering. 150 DPI is a good balance: readable by AI, manageable size. */
    private static final float RENDER_DPI = 150f;

    /** Image format for the intermediate buffer. */
    private static final String IMAGE_FORMAT = "PNG";

    /**
     * Accepts a MultipartFile that may be either a PDF or an image (JPEG/PNG).
     *
     * Returns a base64-encoded PNG string ready to embed in the Anthropic API call.
     *
     * @param file the uploaded file from the user
     * @return base64 string (no data-URL prefix)
     * @throws IOException on file read / render failure
     */
    public String toBase64Image(MultipartFile file) throws IOException {
        String contentType = file.getContentType();
        log.debug("Processing file: {} | type: {}", file.getOriginalFilename(), contentType);

        if (contentType != null && contentType.equalsIgnoreCase("application/pdf")) {
            return renderPdfFirstPage(file);
        } else {
            // Image uploaded directly — just base64-encode it as-is
            return Base64.getEncoder().encodeToString(file.getBytes());
        }
    }

    /**
     * Renders the first page of the PDF at {@code RENDER_DPI} and encodes as PNG.
     */
    private String renderPdfFirstPage(MultipartFile file) throws IOException {
        try (PDDocument document = Loader.loadPDF(file.getBytes())) {
            PDFRenderer renderer = new PDFRenderer(document);

            // Page index 0 = first page
            BufferedImage image = renderer.renderImageWithDPI(0, RENDER_DPI, ImageType.RGB);
            log.info("PDF rendered to image: {}x{} px", image.getWidth(), image.getHeight());

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, IMAGE_FORMAT, baos);
            return Base64.getEncoder().encodeToString(baos.toByteArray());
        }
    }

    /**
     * Returns the MIME type string for the base64 image,
     * which is always PNG after our rendering pipeline.
     */
    public String getImageMimeType(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType != null && contentType.equalsIgnoreCase("application/pdf")) {
            return "image/png";   // PDF was rendered to PNG
        }
        return contentType != null ? contentType : "image/png";
    }
}
