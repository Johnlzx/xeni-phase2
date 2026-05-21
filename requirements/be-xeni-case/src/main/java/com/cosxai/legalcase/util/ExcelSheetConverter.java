package com.cosxai.legalcase.util;

import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Excel sheet converter that extracts each sheet as a separate image. Treats each sheet
 * as a "page" for classification purposes.
 */
@Slf4j
public class ExcelSheetConverter {

    // Increased dimensions for better clarity
    private static final int DEFAULT_PAGE_WIDTH = 2400; // 2x for higher resolution

    private static final int MARGIN = 60;

    private static final int ROW_HEIGHT = 36; // Larger row height

    private static final int HEADER_HEIGHT = 100;

    private static final int FOOTER_HEIGHT = 60;

    private static final int MAX_ROWS_PER_SHEET = 80; // Reduced to fit larger rows

    private static final int MAX_COLS = 15; // Reduced for wider columns

    private static final int BASE_FONT_SIZE = 18; // Base font size for text

    private static final int CELL_PADDING = 8;

    /**
     * Convert Excel file to list of sheet images. Each sheet becomes a separate image for
     * classification.
     * @param fileBytes Excel file bytes
     * @param mimeType MIME type (xlsx or xls)
     * @param dpi DPI for image generation
     * @param maxSheets Maximum number of sheets to process (0 = all)
     * @return List of sheet images
     */
    public static List<ExcelSheetImage> convertExcelToSheetImages(byte[] fileBytes, String mimeType, int dpi,
            int maxSheets) {
        List<ExcelSheetImage> sheetImages = new ArrayList<>();

        try (ByteArrayInputStream bis = new ByteArrayInputStream(fileBytes);
                Workbook workbook = createWorkbook(bis, mimeType)) {

            int totalSheets = workbook.getNumberOfSheets();
            int sheetsToProcess = maxSheets > 0 ? Math.min(maxSheets, totalSheets) : totalSheets;

            log.info("Processing Excel file with {} sheets (processing {})", totalSheets, sheetsToProcess);

            for (int i = 0; i < sheetsToProcess; i++) {
                Sheet sheet = workbook.getSheetAt(i);
                String sheetName = sheet.getSheetName();

                try {
                    ExcelSheetImage sheetImage = convertSheetToImage(sheet, i, totalSheets, dpi);
                    sheetImages.add(sheetImage);
                    log.debug("Converted sheet '{}' (index {}) to image", sheetName, i);
                }
                catch (Exception e) {
                    log.warn("Failed to convert sheet '{}': {}", sheetName, e.getMessage());
                    // Create error image for failed sheet
                    sheetImages.add(createErrorSheetImage(sheetName, i, totalSheets, e.getMessage(), dpi));
                }
            }

            log.info("Excel conversion completed: {} sheet images created", sheetImages.size());
            return sheetImages;

        }
        catch (Exception e) {
            log.error("Failed to process Excel file: {}", e.getMessage(), e);
            // Return single error image
            sheetImages.add(createErrorSheetImage("Error", 0, 1, e.getMessage(), dpi));
            return sheetImages;
        }
    }

    /**
     * Create appropriate workbook based on MIME type.
     */
    private static Workbook createWorkbook(ByteArrayInputStream bis, String mimeType) throws IOException {
        if (isXlsxFile(mimeType)) {
            return new XSSFWorkbook(bis);
        }
        else {
            return new HSSFWorkbook(bis);
        }
    }

    /**
     * Check if file is XLSX format.
     */
    public static boolean isXlsxFile(String mimeType) {
        return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet".equalsIgnoreCase(mimeType);
    }

    /**
     * Check if file is XLS format.
     */
    public static boolean isXlsFile(String mimeType) {
        return "application/vnd.ms-excel".equalsIgnoreCase(mimeType);
    }

    /**
     * Check if file is any Excel format.
     */
    public static boolean isExcelFile(String mimeType) {
        return isXlsxFile(mimeType) || isXlsFile(mimeType);
    }

    /**
     * Convert a single sheet to an image with high clarity. Supports multi-line cells
     * with proper text wrapping.
     */
    private static ExcelSheetImage convertSheetToImage(Sheet sheet, int sheetIndex, int totalSheets, int dpi)
            throws IOException {
        String sheetName = sheet.getSheetName();

        // Collect sheet data
        List<List<String>> rows = extractSheetData(sheet);
        int rowCount = rows.size();
        int colCount = rows.isEmpty() ? 0 : rows.stream().mapToInt(List::size).max().orElse(0);

        // Calculate dimensions with DPI scaling for high resolution
        double scale = Math.max(1.0, dpi / 150.0);
        int pageWidth = (int) (DEFAULT_PAGE_WIDTH * scale);
        int maxCols = Math.min(colCount, MAX_COLS);
        int colWidth = maxCols > 0 ? (pageWidth - 2 * (int) (MARGIN * scale)) / maxCols : 150;
        int baseRowHeight = (int) (ROW_HEIGHT * scale);
        int headerHeight = (int) (HEADER_HEIGHT * scale);
        int footerHeight = (int) (FOOTER_HEIGHT * scale);
        int margin = (int) (MARGIN * scale);
        int fontSize = (int) (BASE_FONT_SIZE * scale);
        int cellPadding = (int) (CELL_PADDING * scale);
        int lineHeight = (int) (fontSize * 1.3);
        int cellTextWidth = colWidth - 2 * cellPadding;

        // Create temp graphics for font metrics
        BufferedImage tempImage = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        Graphics2D tempG2d = tempImage.createGraphics();
        Font cellFont = new Font("Consolas", Font.PLAIN, fontSize);
        tempG2d.setFont(cellFont);
        FontMetrics fm = tempG2d.getFontMetrics();

        // Pre-calculate wrapped lines for each cell and determine row heights
        int maxRows = Math.min(rowCount, MAX_ROWS_PER_SHEET);
        List<List<List<String>>> allRowCellLines = new ArrayList<>();
        List<Integer> rowHeights = new ArrayList<>();

        for (int r = 0; r < maxRows; r++) {
            List<String> row = r < rows.size() ? rows.get(r) : List.of();
            List<List<String>> cellLines = new ArrayList<>();
            int maxLinesInRow = 1;

            for (int c = 0; c < maxCols; c++) {
                String cellValue = c < row.size() ? row.get(c) : "";
                List<String> lines = wrapText(cellValue, fm, cellTextWidth);
                cellLines.add(lines);
                maxLinesInRow = Math.max(maxLinesInRow, lines.size());
            }

            allRowCellLines.add(cellLines);
            int dynamicRowHeight = Math.max(baseRowHeight, maxLinesInRow * lineHeight + 2 * cellPadding);
            rowHeights.add(dynamicRowHeight);
        }
        tempG2d.dispose();

        // Calculate total content height
        int contentHeight = rowHeights.stream().mapToInt(Integer::intValue).sum();
        int imageHeight = headerHeight + contentHeight + footerHeight + 2 * margin;

        // Create high-quality image
        BufferedImage image = new BufferedImage(pageWidth, imageHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = image.createGraphics();

        // Enable high-quality rendering
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        // White background
        g2d.setColor(Color.WHITE);
        g2d.fillRect(0, 0, pageWidth, imageHeight);

        // Draw header with larger fonts
        int currentY = margin;
        g2d.setColor(new Color(34, 139, 34)); // Forest green for Excel
        g2d.setFont(new Font("Arial", Font.BOLD, fontSize + 6));
        g2d.drawString(String.format("Sheet: %s", sheetName), margin, currentY + (int) (35 * scale));

        g2d.setColor(new Color(100, 100, 100));
        g2d.setFont(new Font("Arial", Font.PLAIN, fontSize - 2));
        g2d.drawString(
                String.format("Sheet %d of %d | %d rows x %d columns", sheetIndex + 1, totalSheets, rowCount, colCount),
                margin, currentY + (int) (65 * scale));

        // Separator line
        currentY += headerHeight;
        g2d.setColor(new Color(180, 180, 180));
        g2d.fillRect(margin, currentY - (int) (15 * scale), pageWidth - 2 * margin, 2);

        // Draw table content with multi-line support
        g2d.setFont(cellFont);
        fm = g2d.getFontMetrics();

        for (int r = 0; r < maxRows; r++) {
            int rowHeight = rowHeights.get(r);
            List<List<String>> cellLines = allRowCellLines.get(r);

            // Alternate row background
            if (r % 2 == 0) {
                g2d.setColor(new Color(248, 248, 248));
                g2d.fillRect(margin, currentY, pageWidth - 2 * margin, rowHeight);
            }

            // Draw cells with multi-line text
            for (int c = 0; c < maxCols; c++) {
                List<String> lines = cellLines.get(c);
                int cellX = margin + c * colWidth;

                // Draw cell border
                g2d.setColor(new Color(200, 200, 200));
                g2d.drawRect(cellX, currentY, colWidth, rowHeight);

                // Draw cell text (multiple lines)
                g2d.setColor(Color.BLACK);
                int textY = currentY + cellPadding + fm.getAscent();
                for (String line : lines) {
                    g2d.drawString(line, cellX + cellPadding, textY);
                    textY += lineHeight;
                }
            }

            currentY += rowHeight;
        }

        // Truncation notice with larger font
        if (rowCount > MAX_ROWS_PER_SHEET || colCount > MAX_COLS) {
            g2d.setColor(new Color(255, 140, 0));
            g2d.setFont(new Font("Arial", Font.ITALIC, fontSize - 2));
            String truncMsg = String.format("(Showing %d/%d rows, %d/%d columns)", maxRows, rowCount, maxCols,
                    colCount);
            g2d.drawString(truncMsg, margin, currentY + 15);
        }

        // Footer
        g2d.setColor(Color.GRAY);
        g2d.setFont(new Font("Arial", Font.ITALIC, Math.max(9, (int) (10 * scale))));
        String footerText = String.format("Excel Sheet Preview - %s", sheetName);
        g2d.drawString(footerText, margin, imageHeight - margin);

        g2d.dispose();

        // Convert to base64
        String base64Content = convertImageToBase64(image);

        return ExcelSheetImage.builder()
            .sheetIndex(sheetIndex)
            .sheetName(sheetName)
            .base64Content(base64Content)
            .mimeType("image/png")
            .width(image.getWidth())
            .height(image.getHeight())
            .rowCount(rowCount)
            .columnCount(colCount)
            .totalSheets(totalSheets)
            .build();
    }

    /**
     * Wrap text to fit within maxWidth, preserving explicit line breaks from Excel cells.
     * First splits by newlines (\n), then wraps each segment by width.
     * @param text The text to wrap
     * @param fm FontMetrics for width calculation
     * @param maxWidth Maximum width in pixels
     * @return List of lines after wrapping
     */
    private static List<String> wrapText(String text, FontMetrics fm, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            lines.add("");
            return lines;
        }

        // First, split by explicit line breaks (Excel cell line breaks: \n or \r\n)
        String[] explicitLines = text.split("\r?\n");

        for (String explicitLine : explicitLines) {
            String trimmed = explicitLine.trim();
            if (trimmed.isEmpty()) {
                lines.add("");
                continue;
            }

            // Then wrap by width
            String[] words = trimmed.split("\\s+");
            StringBuilder currentLine = new StringBuilder();

            for (String word : words) {
                if (currentLine.length() == 0) {
                    currentLine.append(word);
                }
                else {
                    String testLine = currentLine + " " + word;
                    if (fm.stringWidth(testLine) <= maxWidth) {
                        currentLine.append(" ").append(word);
                    }
                    else {
                        lines.add(currentLine.toString());
                        currentLine = new StringBuilder(word);
                    }
                }
            }

            if (currentLine.length() > 0) {
                lines.add(currentLine.toString());
            }
        }

        return lines.isEmpty() ? List.of("") : lines;
    }

    /**
     * Extract data from sheet as list of string rows.
     */
    private static List<List<String>> extractSheetData(Sheet sheet) {
        List<List<String>> rows = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();

        for (Row row : sheet) {
            if (row == null)
                continue;

            List<String> rowData = new ArrayList<>();
            for (int c = 0; c < row.getLastCellNum(); c++) {
                Cell cell = row.getCell(c, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK);
                String value = formatter.formatCellValue(cell);
                rowData.add(value != null ? value.trim() : "");
            }

            // Skip completely empty rows
            if (rowData.stream().anyMatch(s -> !s.isEmpty())) {
                rows.add(rowData);
            }
        }

        return rows;
    }

    /**
     * Create error image for failed sheet conversion.
     */
    private static ExcelSheetImage createErrorSheetImage(String sheetName, int sheetIndex, int totalSheets,
            String errorMessage, int dpi) {
        double scale = dpi / 150.0;
        int pageWidth = (int) (DEFAULT_PAGE_WIDTH * scale);
        int pageHeight = 300;

        BufferedImage image = new BufferedImage(pageWidth, pageHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = image.createGraphics();

        g2d.setColor(Color.WHITE);
        g2d.fillRect(0, 0, pageWidth, pageHeight);

        g2d.setColor(Color.RED);
        g2d.setFont(new Font("Arial", Font.BOLD, 16));
        g2d.drawString("Sheet Conversion Error: " + sheetName, 50, 100);

        g2d.setFont(new Font("Arial", Font.PLAIN, 12));
        g2d.drawString(errorMessage, 50, 130);

        g2d.dispose();

        try {
            String base64Content = convertImageToBase64(image);
            return ExcelSheetImage.builder()
                .sheetIndex(sheetIndex)
                .sheetName(sheetName)
                .base64Content(base64Content)
                .mimeType("image/png")
                .width(image.getWidth())
                .height(image.getHeight())
                .rowCount(0)
                .columnCount(0)
                .totalSheets(totalSheets)
                .build();
        }
        catch (IOException e) {
            log.error("Failed to create error sheet image", e);
            return ExcelSheetImage.builder()
                .sheetIndex(sheetIndex)
                .sheetName(sheetName)
                .base64Content("")
                .mimeType("image/png")
                .totalSheets(totalSheets)
                .build();
        }
    }

    /**
     * Convert BufferedImage to base64 string.
     */
    private static String convertImageToBase64(BufferedImage image) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(image, "PNG", baos);
            return Base64.getEncoder().encodeToString(baos.toByteArray());
        }
    }

    /**
     * Data class for Excel sheet image.
     */
    @Data
    @Builder
    public static class ExcelSheetImage {

        private int sheetIndex;

        private String sheetName;

        private String base64Content;

        private String mimeType;

        private int width;

        private int height;

        private int rowCount;

        private int columnCount;

        private int totalSheets;

    }

}
