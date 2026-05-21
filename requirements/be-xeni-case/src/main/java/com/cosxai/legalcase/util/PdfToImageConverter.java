package com.cosxai.legalcase.util;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.awt.image.RescaleOp;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Utility class for converting PDF documents to images using Apache PDFBox. Supports
 * conversion of single or multiple pages to base64-encoded images.
 *
 * Features: - Configurable image enhancement (can be disabled for text-heavy PDFs) - Font
 * fallback configuration for better font rendering - High-quality text rendering with
 * subsampling support
 */
@Slf4j
public class PdfToImageConverter {

    public static final int DEFAULT_DPI = 200; // Increased from 150 for better quality

    public static final int MAX_PAGES = 100; // Limit to prevent performance issues

    public static final String DEFAULT_IMAGE_FORMAT = "PNG";

    // Image enhancement defaults - disabled by default for better text fidelity
    public static final float DEFAULT_CONTRAST = 1.0f; // 1.0 = no change (was 1.2f)

    public static final float DEFAULT_BRIGHTNESS = 0f; // No brightness adjustment (was
                                                       // 10f)

    public static final boolean DEFAULT_SHARPEN = false; // Disabled for text clarity (was
                                                         // true)

    // Flag to track font configuration initialization
    private static final AtomicBoolean fontConfigInitialized = new AtomicBoolean(false);

    // Common system font directories by OS
    private static final String[] FONT_DIRECTORIES = {
            // macOS
            "/System/Library/Fonts", "/Library/Fonts", System.getProperty("user.home") + "/Library/Fonts",
            // Linux
            "/usr/share/fonts", "/usr/local/share/fonts", System.getProperty("user.home") + "/.fonts",
            // Windows
            "C:/Windows/Fonts" };

    static {
        initializeFontConfiguration();
    }

    /**
     * Initialize font fallback configuration for better PDF rendering. This configures
     * PDFBox to use system fonts as fallbacks when PDF fonts are not embedded or
     * available.
     */
    private static synchronized void initializeFontConfiguration() {
        if (fontConfigInitialized.getAndSet(true)) {
            return; // Already initialized
        }

        try {
            log.info("Initializing PDF font fallback configuration...");

            // Configure Java2D for better font rendering
            System.setProperty("sun.java2d.cmm", "sun.java2d.cmm.kcms.KcmsServiceProvider");

            // Enable font anti-aliasing for better text quality
            System.setProperty("awt.useSystemAAFontSettings", "on");
            System.setProperty("swing.aatext", "true");

            // Log available font directories
            int fontsFound = 0;
            for (String fontDir : FONT_DIRECTORIES) {
                File dir = new File(fontDir);
                if (dir.exists() && dir.isDirectory()) {
                    File[] fontFiles = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".ttf")
                            || name.toLowerCase().endsWith(".otf") || name.toLowerCase().endsWith(".ttc"));
                    if (fontFiles != null) {
                        fontsFound += fontFiles.length;
                        log.debug("Found {} fonts in: {}", fontFiles.length, fontDir);
                    }
                }
            }

            log.info("Font configuration initialized. Found {} system font files.", fontsFound);

            // Log GraphicsEnvironment available fonts for debugging
            if (log.isDebugEnabled()) {
                GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
                String[] fontFamilies = ge.getAvailableFontFamilyNames();
                log.debug("Available font families: {}", fontFamilies.length);
            }

        }
        catch (Exception e) {
            log.warn("Failed to initialize font configuration: {}", e.getMessage());
        }
    }

    /**
     * Convert PDF to images with enhancement disabled (best for text documents).
     * @param pdfBytes PDF file content as byte array
     * @param dpi DPI for image conversion (higher = better quality but larger files)
     * @param maxPages Maximum number of pages to convert
     * @return List of PdfPageImage objects containing image data and metadata
     */
    public static List<PdfPageImage> convertPdfToImages(byte[] pdfBytes, int dpi, int maxPages) {
        // Default: no enhancement for better text fidelity
        return convertPdfToImages(pdfBytes, dpi, maxPages, false);
    }

    /**
     * Convert PDF to images with configurable enhancement.
     * @param pdfBytes PDF file content as byte array
     * @param dpi DPI for image conversion (higher = better quality but larger files)
     * @param maxPages Maximum number of pages to convert
     * @param applyEnhancement Whether to apply image enhancement (contrast, brightness,
     * sharpening). Set to false for text-heavy documents to preserve font clarity.
     * @return List of PdfPageImage objects containing image data and metadata
     */
    public static List<PdfPageImage> convertPdfToImages(byte[] pdfBytes, int dpi, int maxPages,
            boolean applyEnhancement) {
        List<PdfPageImage> images = new ArrayList<>();

        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdfBytes))) {
            int totalPages = document.getNumberOfPages();
            int pagesToProcess = Math.min(totalPages, Math.min(maxPages, MAX_PAGES));

            log.debug("Converting PDF to images: {} total pages, processing first {} pages at {}dpi, enhancement={}",
                    totalPages, pagesToProcess, dpi, applyEnhancement);

            // Create renderer with optimized settings for text rendering
            PDFRenderer renderer = new PDFRenderer(document);

            // Enable subsampling for better quality on scaled images
            renderer.setSubsamplingAllowed(true);

            for (int pageIndex = 0; pageIndex < pagesToProcess; pageIndex++) {
                try {
                    // Render page to BufferedImage with high-quality settings
                    BufferedImage bufferedImage = renderPageWithQuality(renderer, pageIndex, dpi);

                    // Only apply enhancement if explicitly requested (e.g., for scanned
                    // documents)
                    if (applyEnhancement) {
                        bufferedImage = enhanceImage(bufferedImage);
                    }

                    // Convert to base64
                    String base64Image = convertImageToBase64(bufferedImage, DEFAULT_IMAGE_FORMAT);

                    // Create page image object
                    PdfPageImage pageImage = new PdfPageImage();
                    pageImage.setPageNumber(pageIndex + 1);
                    pageImage.setBase64Content(base64Image);
                    pageImage.setMimeType("image/" + DEFAULT_IMAGE_FORMAT.toLowerCase());
                    pageImage.setWidth(bufferedImage.getWidth());
                    pageImage.setHeight(bufferedImage.getHeight());
                    pageImage.setDpi(dpi);

                    images.add(pageImage);

                    log.debug("Converted PDF page {} to image: {}x{} pixels, enhancement={}", pageIndex + 1,
                            bufferedImage.getWidth(), bufferedImage.getHeight(), applyEnhancement);

                }
                catch (Exception e) {
                    log.warn("Failed to convert PDF page {} to image: {}", pageIndex + 1, e.getMessage());
                    // Continue with next page instead of failing completely
                }
            }

            log.debug("Successfully converted {} pages to images", images.size());

        }
        catch (IOException e) {
            log.error("Failed to load PDF document for conversion: {}", e.getMessage(), e);
            throw new RuntimeException("PDF to image conversion failed: " + e.getMessage(), e);
        }

        return images;
    }

    /**
     * Render a PDF page with high-quality settings optimized for text. Uses ARGB color
     * model for better font rendering with transparency support.
     */
    private static BufferedImage renderPageWithQuality(PDFRenderer renderer, int pageIndex, int dpi)
            throws IOException {
        // Use ARGB for better text anti-aliasing (supports transparency)
        BufferedImage image = renderer.renderImageWithDPI(pageIndex, dpi, ImageType.RGB);

        // Convert to TYPE_INT_RGB with white background for consistent output
        BufferedImage rgbImage = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = rgbImage.createGraphics();

        // Configure high-quality rendering hints for text
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

        // Fill with white background
        g2d.setColor(Color.WHITE);
        g2d.fillRect(0, 0, rgbImage.getWidth(), rgbImage.getHeight());

        // Draw the PDF page image
        g2d.drawImage(image, 0, 0, null);
        g2d.dispose();

        return rgbImage;
    }

    /**
     * Detect if a PDF is likely a scanned document (image-based) vs text-based. Scanned
     * PDFs typically have large images and little extractable text.
     * @param pdfBytes PDF file content
     * @return true if the PDF appears to be scanned/image-based
     */
    public static boolean isScannedPdf(byte[] pdfBytes) {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdfBytes))) {
            int totalPages = document.getNumberOfPages();
            if (totalPages == 0) {
                return false;
            }

            // Check first few pages for scanned characteristics
            int pagesToCheck = Math.min(3, totalPages);
            int imageBasedPages = 0;

            for (int i = 0; i < pagesToCheck; i++) {
                PDPage page = document.getPage(i);

                // Check for large images that cover most of the page
                PDResources resources = page.getResources();
                if (resources != null) {
                    int largeImageCount = 0;
                    float pageArea = page.getMediaBox().getWidth() * page.getMediaBox().getHeight();

                    for (COSName name : resources.getXObjectNames()) {
                        PDXObject xObject = resources.getXObject(name);
                        if (xObject instanceof PDImageXObject image) {
                            float imageArea = image.getWidth() * image.getHeight();
                            // If image covers more than 50% of page area, likely scanned
                            if (imageArea > pageArea * 0.5) {
                                largeImageCount++;
                            }
                        }
                    }

                    if (largeImageCount > 0) {
                        imageBasedPages++;
                    }
                }
            }

            // Also check for extractable text
            PDFTextStripper textStripper = new PDFTextStripper();
            textStripper.setStartPage(1);
            textStripper.setEndPage(Math.min(3, totalPages));
            String text = textStripper.getText(document);

            // If most pages have large images and little text, it's likely scanned
            boolean hasLittleText = text.trim().length() < 100 * pagesToCheck;
            boolean mostPagesAreImages = imageBasedPages >= pagesToCheck * 0.5;

            boolean isScanned = mostPagesAreImages && hasLittleText;
            log.debug("PDF scan detection: pages={}, imageBasedPages={}, textLength={}, isScanned={}", totalPages,
                    imageBasedPages, text.trim().length(), isScanned);

            return isScanned;

        }
        catch (Exception e) {
            log.warn("Failed to detect if PDF is scanned: {}", e.getMessage());
            return false; // Default to text-based (no enhancement)
        }
    }

    /**
     * Smart PDF conversion that automatically detects if enhancement should be applied.
     * Applies enhancement only for scanned/image-based PDFs.
     * @param pdfBytes PDF file content as byte array
     * @param dpi DPI for image conversion
     * @param maxPages Maximum number of pages to convert
     * @return List of PdfPageImage objects
     */
    public static List<PdfPageImage> convertPdfToImagesSmart(byte[] pdfBytes, int dpi, int maxPages) {
        boolean isScanned = isScannedPdf(pdfBytes);
        log.info("Smart PDF conversion: detected as {} PDF, enhancement={}", isScanned ? "scanned" : "text-based",
                isScanned);
        return convertPdfToImages(pdfBytes, dpi, maxPages, isScanned);
    }

    /**
     * Convert PDF to images using default settings
     * @param pdfBytes PDF file content as byte array
     * @return List of PdfPageImage objects
     */
    public static List<PdfPageImage> convertPdfToImages(byte[] pdfBytes) {
        return convertPdfToImages(pdfBytes, DEFAULT_DPI, MAX_PAGES);
    }

    /**
     * Convert PDF to images with optional export to files for debugging/preview.
     * @param pdfBytes PDF file content as byte array
     * @param dpi DPI for image conversion
     * @param maxPages Maximum number of pages to convert
     * @param exportEnabled Whether to export images to files
     * @param exportDir Directory to export images to
     * @param documentId Optional document ID for naming exported files
     * @return List of PdfPageImage objects
     */
    public static List<PdfPageImage> convertPdfToImages(byte[] pdfBytes, int dpi, int maxPages, boolean exportEnabled,
            String exportDir, String documentId) {
        return convertPdfToImages(pdfBytes, dpi, maxPages, exportEnabled, exportDir, documentId, false);
    }

    /**
     * Convert PDF to images with optional export and configurable enhancement.
     * @param pdfBytes PDF file content as byte array
     * @param dpi DPI for image conversion
     * @param maxPages Maximum number of pages to convert
     * @param exportEnabled Whether to export images to files
     * @param exportDir Directory to export images to
     * @param documentId Optional document ID for naming exported files
     * @param applyEnhancement Whether to apply image enhancement (set true for scanned
     * documents)
     * @return List of PdfPageImage objects
     */
    public static List<PdfPageImage> convertPdfToImages(byte[] pdfBytes, int dpi, int maxPages, boolean exportEnabled,
            String exportDir, String documentId, boolean applyEnhancement) {
        List<PdfPageImage> images = new ArrayList<>();

        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdfBytes))) {
            int totalPages = document.getNumberOfPages();
            int pagesToProcess = Math.min(totalPages, Math.min(maxPages, MAX_PAGES));

            log.debug("Converting PDF to images: {} total pages, processing first {} pages at {}dpi, enhancement={}",
                    totalPages, pagesToProcess, dpi, applyEnhancement);

            // Create renderer with optimized settings for text rendering
            PDFRenderer renderer = new PDFRenderer(document);
            renderer.setSubsamplingAllowed(true);

            // Prepare export directory if enabled
            Path exportPath = null;
            if (exportEnabled && exportDir != null && !exportDir.isBlank()) {
                exportPath = prepareExportDirectory(exportDir, documentId);
            }

            for (int pageIndex = 0; pageIndex < pagesToProcess; pageIndex++) {
                try {
                    // Render page to BufferedImage with high-quality settings
                    BufferedImage bufferedImage = renderPageWithQuality(renderer, pageIndex, dpi);

                    // Only apply enhancement if explicitly requested
                    if (applyEnhancement) {
                        bufferedImage = enhanceImage(bufferedImage);
                    }

                    // Export to file if enabled
                    if (exportPath != null) {
                        exportImageToFile(bufferedImage, exportPath, pageIndex + 1);
                    }

                    // Convert to base64
                    String base64Image = convertImageToBase64(bufferedImage, DEFAULT_IMAGE_FORMAT);

                    // Create page image object
                    PdfPageImage pageImage = new PdfPageImage();
                    pageImage.setPageNumber(pageIndex + 1);
                    pageImage.setBase64Content(base64Image);
                    pageImage.setMimeType("image/" + DEFAULT_IMAGE_FORMAT.toLowerCase());
                    pageImage.setWidth(bufferedImage.getWidth());
                    pageImage.setHeight(bufferedImage.getHeight());
                    pageImage.setDpi(dpi);

                    images.add(pageImage);

                    log.debug("Converted PDF page {} to image: {}x{} pixels, enhancement={}", pageIndex + 1,
                            bufferedImage.getWidth(), bufferedImage.getHeight(), applyEnhancement);

                }
                catch (Exception e) {
                    log.warn("Failed to convert PDF page {} to image: {}", pageIndex + 1, e.getMessage());
                }
            }

            if (exportPath != null) {
                log.info("Exported {} images to: {}", images.size(), exportPath);
            }

            log.debug("Successfully converted {} pages to images", images.size());

        }
        catch (IOException e) {
            log.error("Failed to load PDF document for conversion: {}", e.getMessage(), e);
            throw new RuntimeException("PDF to image conversion failed: " + e.getMessage(), e);
        }

        return images;
    }

    /**
     * Prepare export directory with timestamp subdirectory
     */
    private static Path prepareExportDirectory(String exportDir, String documentId) {
        try {
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            String subDir = documentId != null ? documentId + "_" + timestamp : timestamp;
            Path exportPath = Paths.get(exportDir, subDir);
            Files.createDirectories(exportPath);
            log.info("Created export directory: {}", exportPath);
            return exportPath;
        }
        catch (IOException e) {
            log.error("Failed to create export directory: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Export BufferedImage to file
     */
    private static void exportImageToFile(BufferedImage image, Path exportPath, int pageNumber) {
        try {
            String filename = String.format("page_%03d.%s", pageNumber, DEFAULT_IMAGE_FORMAT.toLowerCase());
            Path filePath = exportPath.resolve(filename);
            ImageIO.write(image, DEFAULT_IMAGE_FORMAT, filePath.toFile());
            log.debug("Exported image to: {}", filePath);
        }
        catch (IOException e) {
            log.warn("Failed to export image for page {}: {}", pageNumber, e.getMessage());
        }
    }

    /**
     * Enhance image quality by applying contrast, brightness, and sharpening
     * @param original Original BufferedImage
     * @param contrast Contrast multiplier (1.0 = no change, >1.0 = more contrast)
     * @param brightness Brightness offset (0 = no change, >0 = brighter)
     * @param sharpen Whether to apply sharpening
     * @return Enhanced BufferedImage
     */
    public static BufferedImage enhanceImage(BufferedImage original, float contrast, float brightness,
            boolean sharpen) {
        BufferedImage result = original;

        try {
            // Step 1: Apply contrast and brightness using RescaleOp
            if (contrast != 1.0f || brightness != 0f) {
                RescaleOp rescaleOp = new RescaleOp(contrast, brightness, null);
                BufferedImage contrastImage = new BufferedImage(result.getWidth(), result.getHeight(),
                        BufferedImage.TYPE_INT_RGB);
                rescaleOp.filter(result, contrastImage);
                result = contrastImage;
                log.trace("Applied contrast={}, brightness={}", contrast, brightness);
            }

            // Step 2: Apply sharpening using convolution kernel
            if (sharpen) {
                result = applySharpen(result);
                log.trace("Applied sharpening filter");
            }

            log.debug("Image enhancement completed: {}x{}", result.getWidth(), result.getHeight());
        }
        catch (Exception e) {
            log.warn("Image enhancement failed, returning original: {}", e.getMessage());
            return original;
        }

        return result;
    }

    /**
     * Apply sharpening filter using convolution
     */
    private static BufferedImage applySharpen(BufferedImage image) {
        // Sharpening kernel (3x3 unsharp mask)
        float[] sharpenKernel = { 0f, -0.5f, 0f, -0.5f, 3f, -0.5f, 0f, -0.5f, 0f };

        Kernel kernel = new Kernel(3, 3, sharpenKernel);
        ConvolveOp convolveOp = new ConvolveOp(kernel, ConvolveOp.EDGE_NO_OP, null);

        BufferedImage sharpened = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        convolveOp.filter(image, sharpened);

        return sharpened;
    }

    /**
     * Enhance image with default settings
     */
    public static BufferedImage enhanceImage(BufferedImage original) {
        return enhanceImage(original, DEFAULT_CONTRAST, DEFAULT_BRIGHTNESS, DEFAULT_SHARPEN);
    }

    /**
     * Convert BufferedImage to base64 string
     * @param image BufferedImage to convert
     * @param format Image format (PNG, JPEG, etc.)
     * @return Base64-encoded image string
     */
    private static String convertImageToBase64(BufferedImage image, String format) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(image, format, baos);
            byte[] imageBytes = baos.toByteArray();
            return Base64.getEncoder().encodeToString(imageBytes);
        }
    }

    /**
     * Get text description for PDF that will be converted to images
     * @param pdfBytes PDF content
     * @param images Converted images
     * @return Description text for AI processing
     */
    public static String generatePdfImageDescription(byte[] pdfBytes, List<PdfPageImage> images) {
        StringBuilder description = new StringBuilder();

        description.append("=== PDF DOCUMENT CONVERTED TO IMAGES ===\n");
        description.append(String.format("Original PDF Size: %.2f MB (%d bytes)\n", pdfBytes.length / (1024.0 * 1024.0),
                pdfBytes.length));
        description.append(String.format("Converted Pages: %d\n", images.size()));

        for (PdfPageImage image : images) {
            description.append(String.format("Page %d: %dx%d pixels (%d DPI)\n", image.getPageNumber(),
                    image.getWidth(), image.getHeight(), image.getDpi()));
        }

        description.append("\n=== PROCESSING APPROACH ===\n");
        description.append("This PDF has been converted to high-resolution images for AI vision analysis.\n");
        description
            .append("The AI model can analyze visual content, extract text via OCR, and identify document elements.\n");
        description.append("This approach works well for:\n");
        description.append("- Scanned documents\n");
        description.append("- Documents with complex layouts\n");
        description.append("- Forms with handwritten content\n");
        description.append("- Documents with embedded images or charts\n");

        return description.toString();
    }

    /**
     * Data class to hold PDF page image information
     */
    public static class PdfPageImage {

        private int pageNumber;

        private String base64Content;

        private String mimeType;

        private int width;

        private int height;

        private int dpi;

        // Constructor
        public PdfPageImage() {
        }

        // Getters and setters
        public int getPageNumber() {
            return pageNumber;
        }

        public void setPageNumber(int pageNumber) {
            this.pageNumber = pageNumber;
        }

        public String getBase64Content() {
            return base64Content;
        }

        public void setBase64Content(String base64Content) {
            this.base64Content = base64Content;
        }

        public String getMimeType() {
            return mimeType;
        }

        public void setMimeType(String mimeType) {
            this.mimeType = mimeType;
        }

        public int getWidth() {
            return width;
        }

        public void setWidth(int width) {
            this.width = width;
        }

        public int getHeight() {
            return height;
        }

        public void setHeight(int height) {
            this.height = height;
        }

        public int getDpi() {
            return dpi;
        }

        public void setDpi(int dpi) {
            this.dpi = dpi;
        }

        /**
         * Get estimated size in MB
         */
        public double getEstimatedSizeMB() {
            // Rough calculation: base64 adds ~33% overhead
            return (base64Content != null ? base64Content.length() : 0) / (1024.0 * 1024.0 * 0.75);
        }

        @Override
        public String toString() {
            return String.format("PdfPageImage{page=%d, %dx%d, %d DPI, %.1f MB}", pageNumber, width, height, dpi,
                    getEstimatedSizeMB());
        }

    }

}