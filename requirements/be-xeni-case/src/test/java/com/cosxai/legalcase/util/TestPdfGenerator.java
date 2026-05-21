package com.cosxai.legalcase.util;

import com.cosxai.legalcase.domain.DocumentType;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Comprehensive test PDF generator for PreClassifyStreamHandler testing.
 *
 * Generates realistic document content WITHOUT explicit document type labels, allowing
 * testing of LLM's ability to infer document types from content.
 *
 * Features: - Supports all DocumentType enum values - Configurable page counts per
 * document type - Multi-file generation for cross-document classification testing -
 * Realistic content templates for each document type
 */
public class TestPdfGenerator {

    private static final float MARGIN = 50f;

    private static final float FONT_SIZE_TITLE = 18f;

    private static final float FONT_SIZE_SUBTITLE = 14f;

    private static final float FONT_SIZE_BODY = 11f;

    private static final float FONT_SIZE_SMALL = 9f;

    private static final float LINE_HEIGHT = 16f;

    // Content templates for each document type
    private static final Map<DocumentType, ContentTemplate> CONTENT_TEMPLATES = new HashMap<>();

    static {
        initializeContentTemplates();
    }

    public static void main(String[] args) throws IOException {
        String outputDir = "src/test/resources/test-documents/";
        new File(outputDir).mkdirs();

        // Example 1: Mixed document types in single file (for page-level classification
        // testing)
        generateMixedDocumentPdf(outputDir + "mixed-types-10pages.pdf",
                List.of(new DocumentSpec(DocumentType.PASSPORT, 1), new DocumentSpec(DocumentType.BANK_STATEMENT, 4),
                        new DocumentSpec(DocumentType.ENGLISH_LANGUAGE_CERTIFICATE, 2),
                        new DocumentSpec(DocumentType.BIRTH_CERTIFICATE, 3)));

        // Example 2: Multiple separate files (for cross-document testing)
        generateSeparateDocuments(outputDir,
                List.of(new DocumentSpec(DocumentType.PASSPORT, 1), new DocumentSpec(DocumentType.BANK_STATEMENT, 3),
                        new DocumentSpec(DocumentType.EMPLOYMENT_CONTRACT, 2),
                        new DocumentSpec(DocumentType.TENANCY_AGREEMENT, 2)));

        // Example 3: Complex multi-type scenario
        generateMixedDocumentPdf(outputDir + "complex-case-20pages.pdf",
                List.of(new DocumentSpec(DocumentType.PASSPORT, 1), new DocumentSpec(DocumentType.PREVIOUS_PASSPORT, 1),
                        new DocumentSpec(DocumentType.BANK_STATEMENT, 4), new DocumentSpec(DocumentType.PAYSLIP, 3),
                        new DocumentSpec(DocumentType.P60_FORM, 1), new DocumentSpec(DocumentType.EMPLOYMENT_LETTER, 2),
                        new DocumentSpec(DocumentType.TENANCY_AGREEMENT, 3),
                        new DocumentSpec(DocumentType.UTILITY_BILL, 2),
                        new DocumentSpec(DocumentType.ENGLISH_LANGUAGE_CERTIFICATE, 2),
                        new DocumentSpec(DocumentType.BIRTH_CERTIFICATE, 1)));

        // Example 4: Financial documents only
        generateMixedDocumentPdf(outputDir + "financial-documents.pdf",
                List.of(new DocumentSpec(DocumentType.BANK_STATEMENT, 6), new DocumentSpec(DocumentType.PAYSLIP, 3),
                        new DocumentSpec(DocumentType.P60_FORM, 1),
                        new DocumentSpec(DocumentType.TAX_RETURN_SA302, 2)));

        // Example 5: Identity documents
        generateMixedDocumentPdf(outputDir + "identity-documents.pdf",
                List.of(new DocumentSpec(DocumentType.PASSPORT, 1),
                        new DocumentSpec(DocumentType.NATIONAL_IDENTIFICATION_CARD, 1),
                        new DocumentSpec(DocumentType.BIOMETRIC_RESIDENCE_PERMIT, 1),
                        new DocumentSpec(DocumentType.BIRTH_CERTIFICATE, 2)));

        System.out.println("Test PDFs generated in: " + new File(outputDir).getAbsolutePath());
    }

    /**
     * Document specification: type and page count
     */
    public record DocumentSpec(DocumentType type, int pageCount) {
    }

    /**
     * Generates a single PDF with multiple document types (mixed pages)
     */
    public static void generateMixedDocumentPdf(String outputPath, List<DocumentSpec> specs) throws IOException {
        File outputFile = new File(outputPath);
        outputFile.getParentFile().mkdirs();

        try (PDDocument document = new PDDocument()) {
            int globalPageIndex = 0;
            for (DocumentSpec spec : specs) {
                for (int pageNum = 1; pageNum <= spec.pageCount(); pageNum++) {
                    addDocumentPage(document, spec.type(), pageNum, spec.pageCount(), globalPageIndex++);
                }
            }
            document.save(outputFile);
            System.out.println("Generated: " + outputPath + " (" + document.getNumberOfPages() + " pages)");
        }
    }

    /**
     * Generates separate PDF files for each document type
     */
    public static void generateSeparateDocuments(String outputDir, List<DocumentSpec> specs) throws IOException {
        new File(outputDir).mkdirs();
        int fileIndex = 1;

        for (DocumentSpec spec : specs) {
            String filename = String.format("%02d_%s.pdf", fileIndex++, spec.type().name().toLowerCase());
            String outputPath = outputDir + filename;

            try (PDDocument document = new PDDocument()) {
                for (int pageNum = 1; pageNum <= spec.pageCount(); pageNum++) {
                    addDocumentPage(document, spec.type(), pageNum, spec.pageCount(), pageNum - 1);
                }
                document.save(new File(outputPath));
                System.out.println("Generated: " + outputPath + " (" + document.getNumberOfPages() + " pages)");
            }
        }
    }

    /**
     * Generates a single document type PDF with specified pages
     */
    public static byte[] generateSingleTypePdf(DocumentType type, int pageCount) throws IOException {
        try (PDDocument document = new PDDocument()) {
            for (int pageNum = 1; pageNum <= pageCount; pageNum++) {
                addDocumentPage(document, type, pageNum, pageCount, pageNum - 1);
            }
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            document.save(baos);
            return baos.toByteArray();
        }
    }

    /**
     * Add a document page with realistic content (no explicit type label)
     */
    private static void addDocumentPage(PDDocument document, DocumentType type, int pageNum, int totalPages,
            int globalIndex) throws IOException {

        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);

        ContentTemplate template = CONTENT_TEMPLATES.getOrDefault(type, getDefaultTemplate(type));
        String[] content = template.getContentForPage(pageNum, totalPages);

        try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
            float pageWidth = page.getMediaBox().getWidth();
            float pageHeight = page.getMediaBox().getHeight();
            float yPosition = pageHeight - MARGIN;

            // Draw header/letterhead if available
            if (template.hasHeader() && pageNum == 1) {
                yPosition = drawHeader(contentStream, template, pageWidth, yPosition);
            }

            // Draw content
            yPosition = drawContent(contentStream, content, pageWidth, yPosition);

            // Draw page number for multi-page documents
            if (totalPages > 1) {
                drawPageNumber(contentStream, pageNum, totalPages, pageWidth);
            }

            // Draw footer if available
            if (template.hasFooter()) {
                drawFooter(contentStream, template.getFooter(), pageWidth);
            }
        }
    }

    private static float drawHeader(PDPageContentStream contentStream, ContentTemplate template, float pageWidth,
            float yPosition) throws IOException {

        // Organization/Institution name
        if (template.getOrganization() != null) {
            contentStream.setNonStrokingColor(new Color(0, 51, 102));
            contentStream.beginText();
            contentStream.setFont(PDType1Font.HELVETICA_BOLD, FONT_SIZE_TITLE);
            contentStream.newLineAtOffset(MARGIN, yPosition);
            contentStream.showText(template.getOrganization());
            contentStream.endText();
            yPosition -= 25;
        }

        // Address/Contact info
        if (template.getAddress() != null) {
            contentStream.setNonStrokingColor(Color.DARK_GRAY);
            contentStream.beginText();
            contentStream.setFont(PDType1Font.HELVETICA, FONT_SIZE_SMALL);
            contentStream.newLineAtOffset(MARGIN, yPosition);
            contentStream.showText(template.getAddress());
            contentStream.endText();
            yPosition -= 15;
        }

        // Separator line
        yPosition -= 10;
        contentStream.setStrokingColor(new Color(0, 51, 102));
        contentStream.setLineWidth(1.5f);
        contentStream.moveTo(MARGIN, yPosition);
        contentStream.lineTo(pageWidth - MARGIN, yPosition);
        contentStream.stroke();

        return yPosition - 30;
    }

    private static float drawContent(PDPageContentStream contentStream, String[] lines, float pageWidth,
            float yPosition) throws IOException {

        contentStream.setNonStrokingColor(Color.BLACK);

        for (String line : lines) {
            if (line == null || line.isEmpty()) {
                yPosition -= LINE_HEIGHT;
                continue;
            }

            // Handle special formatting
            if (line.startsWith("##")) {
                // Section header
                contentStream.setFont(PDType1Font.HELVETICA_BOLD, FONT_SIZE_SUBTITLE);
                contentStream.beginText();
                contentStream.newLineAtOffset(MARGIN, yPosition);
                contentStream.showText(line.substring(2).trim());
                contentStream.endText();
                yPosition -= LINE_HEIGHT * 1.5f;
            }
            else if (line.startsWith("**") && line.endsWith("**")) {
                // Bold text
                contentStream.setFont(PDType1Font.HELVETICA_BOLD, FONT_SIZE_BODY);
                contentStream.beginText();
                contentStream.newLineAtOffset(MARGIN, yPosition);
                contentStream.showText(line.substring(2, line.length() - 2));
                contentStream.endText();
                yPosition -= LINE_HEIGHT;
            }
            else if (line.startsWith("  ")) {
                // Indented text (for tables/data)
                contentStream.setFont(PDType1Font.COURIER, FONT_SIZE_BODY);
                contentStream.beginText();
                contentStream.newLineAtOffset(MARGIN + 20, yPosition);
                contentStream.showText(line.trim());
                contentStream.endText();
                yPosition -= LINE_HEIGHT;
            }
            else if (line.startsWith("---")) {
                // Horizontal line
                yPosition -= 5;
                contentStream.setStrokingColor(Color.LIGHT_GRAY);
                contentStream.moveTo(MARGIN, yPosition);
                contentStream.lineTo(pageWidth - MARGIN, yPosition);
                contentStream.stroke();
                yPosition -= 10;
            }
            else {
                // Normal text
                contentStream.setFont(PDType1Font.HELVETICA, FONT_SIZE_BODY);
                contentStream.beginText();
                contentStream.newLineAtOffset(MARGIN, yPosition);
                contentStream.showText(line);
                contentStream.endText();
                yPosition -= LINE_HEIGHT;
            }
        }

        return yPosition;
    }

    private static void drawPageNumber(PDPageContentStream contentStream, int pageNum, int totalPages, float pageWidth)
            throws IOException {
        contentStream.setNonStrokingColor(Color.GRAY);
        contentStream.beginText();
        contentStream.setFont(PDType1Font.HELVETICA, FONT_SIZE_SMALL);
        String pageText = "Page " + pageNum + " of " + totalPages;
        float textWidth = PDType1Font.HELVETICA.getStringWidth(pageText) / 1000 * FONT_SIZE_SMALL;
        contentStream.newLineAtOffset(pageWidth - MARGIN - textWidth, MARGIN);
        contentStream.showText(pageText);
        contentStream.endText();
    }

    private static void drawFooter(PDPageContentStream contentStream, String footer, float pageWidth)
            throws IOException {
        contentStream.setNonStrokingColor(Color.GRAY);
        contentStream.beginText();
        contentStream.setFont(PDType1Font.HELVETICA_OBLIQUE, FONT_SIZE_SMALL);
        contentStream.newLineAtOffset(MARGIN, MARGIN + 15);
        contentStream.showText(footer);
        contentStream.endText();
    }

    // ==================== Content Template System ====================

    private static class ContentTemplate {

        private final String organization;

        private final String address;

        private final String footer;

        private final List<String[]> pageContents;

        ContentTemplate(String organization, String address, String footer, List<String[]> pageContents) {
            this.organization = organization;
            this.address = address;
            this.footer = footer;
            this.pageContents = pageContents;
        }

        boolean hasHeader() {
            return organization != null;
        }

        boolean hasFooter() {
            return footer != null;
        }

        String getOrganization() {
            return organization;
        }

        String getAddress() {
            return address;
        }

        String getFooter() {
            return footer;
        }

        String[] getContentForPage(int pageNum, int totalPages) {
            if (pageContents.isEmpty()) {
                return new String[] { "Content for page " + pageNum };
            }
            int index = Math.min(pageNum - 1, pageContents.size() - 1);
            return pageContents.get(index);
        }

    }

    private static ContentTemplate getDefaultTemplate(DocumentType type) {
        return new ContentTemplate(null, null, null,
                List.<String[]>of(new String[] { "## " + type.getDisplayName(), "",
                        "This is a sample document of type: " + type.getCategory().getDisplayName(), "",
                        type.getDescription() }));
    }

    private static void initializeContentTemplates() {
        // ==================== IDENTITY DOCUMENTS ====================

        CONTENT_TEMPLATES.put(DocumentType.PASSPORT,
                new ContentTemplate(null, null, null,
                        List.<String[]>of(new String[] { "UNITED KINGDOM OF GREAT BRITAIN", "AND NORTHERN IRELAND", "",
                                "## PASSPORT", "", "Type: P", "Code: GBR", "---", "Surname / Nom", "  SMITH", "",
                                "Given Names / Prenoms", "  JOHN WILLIAM", "", "Nationality / Nationalite",
                                "  BRITISH CITIZEN", "", "Date of Birth / Date de naissance", "  15 MAR 1985", "",
                                "Sex / Sexe           Place of Birth", "  M                    LONDON", "",
                                "Date of Issue        Authority", "  20 JAN 2020         IPS", "", "Date of Expiry",
                                "  20 JAN 2030", "", "Passport No / No de passeport", "  533880014", "", "---",
                                "P<GBRSMITH<<JOHN<WILLIAM<<<<<<<<<<<<<<<<<<<<<<<",
                                "5338800147GBR8503151M3001200<<<<<<<<<<<<<<00" })));

        CONTENT_TEMPLATES.put(DocumentType.PREVIOUS_PASSPORT, new ContentTemplate(null, null, null,
                List.<String[]>of(new String[] { "UNITED KINGDOM OF GREAT BRITAIN", "AND NORTHERN IRELAND", "",
                        "## PASSPORT", "", "** CANCELLED **", "", "Type: P", "Code: GBR", "---", "Surname: SMITH",
                        "Given Names: JOHN WILLIAM", "Nationality: BRITISH CITIZEN", "Date of Birth: 15 MAR 1985", "",
                        "Date of Issue: 15 FEB 2010", "Date of Expiry: 15 FEB 2020", "Passport No: 099887766", "",
                        "** This passport has been cancelled **" })));

        CONTENT_TEMPLATES.put(DocumentType.NATIONAL_IDENTIFICATION_CARD, new ContentTemplate(null, null, null,
                List.<String[]>of(new String[] { "REPUBLIC OF POLAND", "RZECZPOSPOLITA POLSKA", "",
                        "## IDENTITY CARD / DOWOD OSOBISTY", "", "Surname / Nazwisko", "  KOWALSKI", "",
                        "Given Names / Imiona", "  JAN ADAM", "", "Date of Birth / Data urodzenia", "  05.07.1990", "",
                        "Place of Birth / Miejsce urodzenia", "  WARSZAWA", "", "Nationality / Obywatelstwo",
                        "  POLSKIE", "", "Document Number: ABC123456", "Valid Until: 05.07.2030" })));

        CONTENT_TEMPLATES.put(DocumentType.BIOMETRIC_RESIDENCE_PERMIT, new ContentTemplate(null, null, null,
                List.<String[]>of(new String[] { "UNITED KINGDOM", "", "## BIOMETRIC RESIDENCE PERMIT", "",
                        "Permit Number: XXXXXXXX", "", "Name: SMITH, JOHN WILLIAM", "Date of Birth: 15/03/1985",
                        "Nationality: INDIAN", "Sex: M", "", "---", "Valid From: 01/01/2023", "Valid Until: 01/01/2026",
                        "", "Category: WORKER - TIER 2 (GENERAL)", "", "Permitted to work",
                        "BRP also acts as proof of right to rent", "", "Issued by: UK Visas and Immigration" })));

        // ==================== CIVIL STATUS DOCUMENTS ====================

        CONTENT_TEMPLATES.put(DocumentType.BIRTH_CERTIFICATE, new ContentTemplate("General Register Office",
                "PO Box 2, Southport PR8 2JD", "Crown Copyright",
                List.of(new String[] { "## CERTIFIED COPY OF AN ENTRY", "", "**BIRTH**", "",
                        "Registration District: Westminster", "Sub-district: City of Westminster", "", "---",
                        "1. Date and Place of Birth", "  Fifteenth March 1985",
                        "  St Mary's Hospital, Paddington, London", "", "2. Name and Surname", "  JOHN WILLIAM SMITH",
                        "", "3. Sex", "  Male", "", "4. Name and Surname of Father", "  ROBERT JAMES SMITH" },
                        new String[] { "5. Place of Birth of Father", "  Manchester, England", "",
                                "6. Occupation of Father", "  Civil Engineer", "",
                                "7. Name, Surname and Maiden Name of Mother",
                                "  SARAH ELIZABETH SMITH formerly JOHNSON", "", "8. Place of Birth of Mother",
                                "  London, England", "", "9. Occupation of Mother", "  Secondary School Teacher", "",
                                "10. Usual Address", "  45 Victoria Street, Westminster, London SW1H 0EU", "", "---",
                                "Certified to be a true copy of an entry", "Date: 10 January 2024" })));

        CONTENT_TEMPLATES.put(DocumentType.MARRIAGE_CERTIFICATE, new ContentTemplate("General Register Office",
                "Certificate Services, Southport", "Crown Copyright",
                List.<String[]>of(new String[] { "## CERTIFIED COPY OF AN ENTRY OF MARRIAGE", "",
                        "Marriage solemnized at: Westminster Register Office", "Registration District: Westminster", "",
                        "---", "Date of Marriage: 15th June 2018", "", "**GROOM**", "  Name: JOHN WILLIAM SMITH",
                        "  Age: 33", "  Condition: Bachelor", "  Occupation: Software Engineer",
                        "  Residence: 25 Oak Road, London", "", "**BRIDE**", "  Name: EMMA LOUISE JONES", "  Age: 30",
                        "  Condition: Spinster", "  Occupation: Doctor", "  Residence: 42 Park Lane, London", "", "---",
                        "Married according to the rites of a Civil Ceremony", "", "Witnesses:", "  1. Robert Smith",
                        "  2. Catherine Jones" })));

        CONTENT_TEMPLATES.put(DocumentType.DIVORCE_CERTIFICATE, new ContentTemplate(
                "Her Majesty's Courts and Tribunals Service", null, "Court Service",
                List.<String[]>of(new String[] { "## DECREE ABSOLUTE", "", "In the Family Court sitting at London",
                        "Case Number: LO19D12345", "", "---", "Between:", "  JOHN WILLIAM SMITH (Petitioner)", "  and",
                        "  JANE MARY SMITH (Respondent)", "", "The marriage solemnized on 20th May 2010",
                        "at Westminster Register Office", "", "between JOHN WILLIAM SMITH and",
                        "JANE MARY SMITH (formerly BROWN)", "", "is hereby dissolved.", "", "---",
                        "Date of Decree Nisi: 15 January 2019", "Date of Decree Absolute: 28 February 2019", "",
                        "Signed: District Judge", "Dated: 28 February 2019" })));

        // ==================== FINANCIAL DOCUMENTS ====================

        CONTENT_TEMPLATES.put(DocumentType.BANK_STATEMENT, new ContentTemplate("HSBC UK Bank plc",
                "1 Centenary Square, Birmingham B1 1HQ", "HSBC UK Bank plc. Registered in England number 09928412",
                List.of(new String[] { "## Bank Statement", "", "Account Name: MR JOHN W SMITH",
                        "Account Number: ********4567", "Sort Code: 40-11-22",
                        "Statement Period: 01 January 2024 to 31 January 2024", "", "---",
                        "**Opening Balance: GBP 25,432.50**", "",
                        "Date        Description                  Paid Out     Paid In     Balance",
                        "  02 Jan    SALARY - ABC COMPANY LTD                  4,500.00    29,932.50",
                        "  03 Jan    RENT PAYMENT                 1,200.00                 28,732.50",
                        "  05 Jan    TESCO STORES                    85.42                 28,647.08",
                        "  08 Jan    TFL TRAVEL                      156.00                28,491.08",
                        "  10 Jan    AMAZON.CO.UK                    45.99                 28,445.09" },
                        new String[] { "Date        Description                  Paid Out     Paid In     Balance",
                                "  12 Jan    EE MOBILE                       35.00                 28,410.09",
                                "  15 Jan    WAITROSE                        112.35                28,297.74",
                                "  18 Jan    DIRECT DEBIT - COUNCIL TAX      145.00                28,152.74",
                                "  20 Jan    STANDING ORDER - SAVINGS        500.00                27,652.74",
                                "  22 Jan    BP PETROL STATION               65.00                 27,587.74",
                                "  25 Jan    RESTAURANT - WAGAMAMA           42.50                 27,545.24",
                                "  28 Jan    MARKS & SPENCER                 89.99                 27,455.25",
                                "  30 Jan    GYM MEMBERSHIP                  49.99                 27,405.26",
                                "  31 Jan    INTEREST CREDIT                            2.15       27,407.41", "",
                                "---", "**Closing Balance: GBP 27,407.41**" },
                        new String[] { "## Statement Summary", "",
                                "Statement Period: 01 February 2024 to 28 February 2024", "",
                                "**Opening Balance: GBP 27,407.41**", "",
                                "Date        Description                  Paid Out     Paid In     Balance",
                                "  01 Feb    SALARY - ABC COMPANY LTD                  4,500.00    31,907.41",
                                "  03 Feb    RENT PAYMENT                 1,200.00                 30,707.41",
                                "  05 Feb    SAINSBURYS                      95.67                 30,611.74",
                                "  07 Feb    UTILITY BILL - EDF              125.00                30,486.74",
                                "  10 Feb    AMAZON PRIME                    8.99                  30,477.75",
                                "  15 Feb    COUNCIL TAX                     145.00                30,332.75",
                                "  20 Feb    SAVINGS TRANSFER                500.00                29,832.75",
                                "  28 Feb    INTEREST                                   2.45        29,835.20", "",
                                "---", "**Closing Balance: GBP 29,835.20**" },
                        new String[] { "## Statement Continued", "", "Statement Period: 01 March 2024 to 31 March 2024",
                                "", "**Opening Balance: GBP 29,835.20**", "", "Total Credits This Period: GBP 4,502.85",
                                "Total Debits This Period: GBP 2,856.42", "", "---",
                                "Average Daily Balance: GBP 30,245.67", "",
                                "This statement shows all transactions on your account.",
                                "Please check entries carefully.", "", "Contact us:", "  Telephone: 03456 040 626",
                                "  Online: hsbc.co.uk", "", "**Closing Balance: GBP 31,481.63**" })));

        CONTENT_TEMPLATES.put(DocumentType.PAYSLIP, new ContentTemplate("ABC Technology Ltd",
                "100 Tech Park, London EC2A 4NE", "Payroll Services - Confidential",
                List.of(new String[] { "## Payslip", "", "Employee: John William Smith",
                        "Employee Number: EMP-2019-0456", "NI Number: AB 12 34 56 C", "Tax Code: 1257L", "",
                        "Pay Period: January 2024", "Pay Date: 28 January 2024", "", "---", "**Payments**",
                        "  Basic Salary                              4,166.67",
                        "  Bonus                                       333.33", "  ---",
                        "  Gross Pay                                 4,500.00", "", "**Deductions**",
                        "  Income Tax                                  583.33",
                        "  National Insurance                          389.52",
                        "  Pension Contribution (5%)                   225.00",
                        "  Student Loan                                 95.00", "  ---",
                        "  Total Deductions                          1,292.85", "", "**Net Pay: GBP 3,207.15**" },
                        new String[] { "## Payslip", "", "Employee: John William Smith",
                                "Employee Number: EMP-2019-0456", "Pay Period: February 2024", "", "---",
                                "**Payments**", "  Basic Salary                              4,166.67", "  ---",
                                "  Gross Pay                                 4,166.67", "", "**Deductions**",
                                "  Income Tax                                  555.55",
                                "  National Insurance                          372.18",
                                "  Pension Contribution (5%)                   208.33", "  ---",
                                "  Total Deductions                          1,136.06", "", "**Net Pay: GBP 3,030.61**",
                                "", "---", "Year to Date:", "  Gross Pay: GBP 8,666.67", "  Tax Paid: GBP 1,138.88",
                                "  NI Paid: GBP 761.70" },
                        new String[] { "## Payslip", "", "Employee: John William Smith",
                                "Employee Number: EMP-2019-0456", "Pay Period: March 2024", "", "---", "**Payments**",
                                "  Basic Salary                              4,166.67",
                                "  Overtime (10 hours @ 1.5x)                  312.50", "  ---",
                                "  Gross Pay                                 4,479.17", "", "**Deductions**",
                                "  Income Tax                                  593.75",
                                "  National Insurance                          398.27",
                                "  Pension Contribution (5%)                   223.96", "  ---",
                                "  Total Deductions                          1,215.98", "",
                                "**Net Pay: GBP 3,263.19**" })));

        CONTENT_TEMPLATES
            .put(DocumentType.P60_FORM, new ContentTemplate("HM Revenue & Customs", null, "P60 End of Year Certificate",
                    List.<String[]>of(new String[] { "## P60 End of Year Certificate", "",
                            "Tax Year: 6 April 2023 to 5 April 2024", "", "---", "Employee Details", "  Surname: SMITH",
                            "  Forenames: JOHN WILLIAM", "  National Insurance Number: AB 12 34 56 C", "",
                            "Employer Details", "  Name: ABC TECHNOLOGY LTD", "  PAYE Reference: 123/AB45678", "",
                            "---", "Pay and Tax", "  Pay in this employment                    54,000.00",
                            "  Tax deducted in this employment            8,462.00", "",
                            "National Insurance Contributions", "  NIC in this employment                     4,674.24",
                            "  Employee's contributions                   4,674.24", "", "---",
                            "Tax Code at 5 April 2024: 1257L", "", "This form is evidence of earnings and tax paid.",
                            "Keep it safe - you may need it for tax purposes." })));

        CONTENT_TEMPLATES.put(DocumentType.TAX_RETURN_SA302,
                new ContentTemplate("HM Revenue & Customs", "Self Assessment", "HMRC", List.of(
                        new String[] { "## Tax Calculation", "", "Tax Year: 2023 to 2024",
                                "Unique Taxpayer Reference (UTR): 1234567890", "Name: MR JOHN WILLIAM SMITH", "", "---",
                                "**Your Income**", "", "Employment income",
                                "  Pay from all employments                 54,000.00", "", "Self-employment income",
                                "  Profit from self-employment               8,500.00", "", "Other income",
                                "  Bank and building society interest          450.00",
                                "  Dividends                                  2,000.00", "", "---",
                                "**Total Income: GBP 64,950.00**" },
                        new String[] { "**Tax Calculation (continued)**", "", "Income Tax",
                                "  Personal Allowance                       12,570.00",
                                "  Basic rate band (20%)                    37,700.00",
                                "  Higher rate band (40%)                   14,680.00", "", "Tax Due",
                                "  Basic rate (37,700 x 20%)                 7,540.00",
                                "  Higher rate (14,680 x 40%)                5,872.00", "  ---",
                                "  Total Income Tax                         13,412.00", "",
                                "Less: Tax deducted at source", "  PAYE                                      8,462.00",
                                "", "---", "**Tax still to pay: GBP 4,950.00**", "",
                                "National Insurance (Class 2 and 4)          1,256.00", "",
                                "**Total amount due: GBP 6,206.00**" })));

        // ==================== ENGLISH LANGUAGE ====================

        CONTENT_TEMPLATES.put(DocumentType.ENGLISH_LANGUAGE_CERTIFICATE, new ContentTemplate("British Council",
                "IELTS Test Centre", "British Council IELTS",
                List.of(new String[] { "## IELTS Test Report Form", "", "Test Report Form Number: 24UK987654321",
                        "Test Date: 15 October 2024", "Test Module: Academic", "", "---", "Candidate Details",
                        "  Family Name: SMITH", "  First Name(s): JOHN WILLIAM", "  Date of Birth: 15/03/1985",
                        "  Country of Origin: United Kingdom", "  First Language: English", "", "---",
                        "**Test Results**", "", "  Listening                      8.0",
                        "  Reading                        7.5", "  Writing                        7.0",
                        "  Speaking                       7.5", "", "---", "**Overall Band Score:            7.5**" },
                        new String[] { "**Test Report Form (continued)**", "", "Test Centre Number: GB001",
                                "Test Centre: British Council London", "", "---", "CEFR Level: C1", "",
                                "This Test Report Form is valid for two years from", "the test date shown above.", "",
                                "Results can be verified at: ielts.org/results", "Verification Code: ABCD-EFGH-1234",
                                "", "---", "Notes:", "- This is an official document",
                                "- Any alteration will invalidate this certificate",
                                "- This result meets the requirements for",
                                "  UK visa applications requiring CEFR B1 or above", "", "Issued by: British Council",
                                "Date of Issue: 22 October 2024" })));

        // ==================== EMPLOYMENT DOCUMENTS ====================

        CONTENT_TEMPLATES.put(DocumentType.EMPLOYMENT_CONTRACT, new ContentTemplate("ABC Technology Ltd",
                "100 Tech Park, London EC2A 4NE", "Confidential Employment Document",
                List.of(new String[] { "## CONTRACT OF EMPLOYMENT", "", "This Agreement is made on 1st January 2020",
                        "", "Between:", "  ABC Technology Ltd (the \"Company\")", "  and",
                        "  John William Smith (the \"Employee\")", "", "---", "**1. POSITION**",
                        "The Company agrees to employ you as Senior Software",
                        "Engineer reporting to the Head of Engineering.", "", "**2. COMMENCEMENT**",
                        "Your employment commenced on 1st January 2020.", "", "**3. PLACE OF WORK**",
                        "Your normal place of work is 100 Tech Park, London.", "", "**4. SALARY**",
                        "Your annual salary is GBP 54,000 payable monthly", "in arrears on the 28th of each month." },
                        new String[] { "**5. HOURS OF WORK**", "Your normal working hours are 37.5 hours per week,",
                                "Monday to Friday, 9:00am to 5:30pm.", "", "**6. HOLIDAY ENTITLEMENT**",
                                "You are entitled to 25 days paid annual leave", "plus bank holidays.", "",
                                "**7. PENSION**", "The Company operates a workplace pension scheme.",
                                "You will be enrolled automatically.", "", "**8. NOTICE PERIOD**",
                                "After the probationary period, either party may",
                                "terminate this agreement by giving three months'", "written notice.", "", "---",
                                "Signed for and on behalf of ABC Technology Ltd:", "",
                                "Director: _____________________", "Date: 1st January 2020", "",
                                "Employee: _____________________", "Date: 1st January 2020" })));

        CONTENT_TEMPLATES.put(DocumentType.EMPLOYMENT_LETTER, new ContentTemplate("ABC Technology Ltd",
                "100 Tech Park, London EC2A 4NE", null,
                List.<String[]>of(new String[] { "Date: 10 January 2024", "", "To Whom It May Concern", "", "---",
                        "**RE: CONFIRMATION OF EMPLOYMENT**", "**Employee: Mr John William Smith**", "",
                        "This letter confirms that Mr John William Smith has been",
                        "employed by ABC Technology Ltd since 1st January 2020.", "",
                        "Current Position: Senior Software Engineer", "Employment Type: Full-time, Permanent",
                        "Annual Salary: GBP 54,000", "", "Mr Smith is a valued member of our team and performs",
                        "his duties to a high standard.", "", "If you require any further information, please do not",
                        "hesitate to contact our HR department.", "", "---", "Yours faithfully,", "", "Sarah Johnson",
                        "HR Manager", "ABC Technology Ltd", "", "Tel: 020 7123 4567", "Email: hr@abctech.co.uk" })));

        // ==================== ACCOMMODATION DOCUMENTS ====================

        CONTENT_TEMPLATES.put(DocumentType.TENANCY_AGREEMENT, new ContentTemplate(null, null, null, List.of(
                new String[] { "## ASSURED SHORTHOLD TENANCY AGREEMENT", "", "This Agreement is made on 1st March 2023",
                        "", "Between:", "  Landlord: London Property Investments Ltd",
                        "  Address: 50 Commercial Street, London E1 6LT", "", "  Tenant: Mr John William Smith",
                        "  Current Address: 25 Oak Road, London SW1", "", "---", "**THE PROPERTY**",
                        "Flat 4, 89 Victoria Road, London SW1P 2PE", "", "**TERM**",
                        "12 months from 1st March 2023 to 28th February 2024", "", "**RENT**",
                        "GBP 1,500 per calendar month, payable on the 1st", "of each month by standing order." },
                new String[] { "**DEPOSIT**", "A deposit of GBP 1,730.77 (equivalent to 5 weeks'",
                        "rent) has been paid and protected with the Deposit",
                        "Protection Service. Reference: DPS-2023-123456", "", "**PERMITTED OCCUPANTS**",
                        "The Property is let for occupation by:", "  - Mr John William Smith (Tenant)", "",
                        "**TENANT'S OBLIGATIONS**", "- Pay the Rent on time", "- Keep the Property in good condition",
                        "- Not sub-let or assign the tenancy", "- Obtain landlord consent for alterations", "", "---",
                        "Signed by Landlord: _________________", "Date: 1st March 2023", "",
                        "Signed by Tenant: _________________", "Date: 1st March 2023" },
                new String[] { "**SCHEDULE OF CONDITION**", "", "The following items are included with the Property:",
                        "", "Living Room:", "  - Sofa (good condition)", "  - Coffee table (good condition)",
                        "  - TV stand (good condition)", "", "Kitchen:", "  - Oven and hob (good condition)",
                        "  - Fridge/freezer (good condition)", "  - Washing machine (good condition)", "", "Bedroom:",
                        "  - Double bed frame and mattress (good condition)", "  - Wardrobe (good condition)", "",
                        "Bathroom:", "  - Bath with shower (good condition)", "  - Toilet and sink (good condition)",
                        "", "Meter Readings at Start:", "  Electricity: 12345", "  Gas: 67890" })));

        CONTENT_TEMPLATES.put(DocumentType.UTILITY_BILL, new ContentTemplate("British Gas",
                "PO Box 227, Rotherham S98 1PD", "Centrica plc",
                List.of(new String[] { "## Your Energy Bill", "", "Account Number: 123 456 7890",
                        "Bill Date: 15 January 2024", "", "---", "Mr John W Smith", "Flat 4", "89 Victoria Road",
                        "London", "SW1P 2PE", "", "---", "**Billing Period: 15 Dec 2023 - 14 Jan 2024**", "", "Gas",
                        "  Previous reading (15 Dec)              1234",
                        "  Current reading (14 Jan)               1456",
                        "  Units used                              222", "  Charge (@ 7.5p per kWh)              16.65",
                        "  Standing charge (31 days @ 28p)        8.68", "  ---",
                        "  Gas total                             25.33" },
                        new String[] { "Electricity", "  Previous reading (15 Dec)              5678",
                                "  Current reading (14 Jan)               5890",
                                "  Units used                              212",
                                "  Charge (@ 29p per kWh)               61.48",
                                "  Standing charge (31 days @ 46p)       14.26", "  ---",
                                "  Electricity total                     75.74", "", "---",
                                "**Total charges this period:       GBP 101.07**", "",
                                "Previous balance:                         0.00",
                                "Payment received - thank you:          -95.00", "", "---", "**Amount due: GBP 6.07**",
                                "Payment due by: 29 January 2024", "", "Your Direct Debit will collect this amount",
                                "automatically on or after the due date." })));

        CONTENT_TEMPLATES.put(DocumentType.COUNCIL_TAX_BILL, new ContentTemplate("Westminster City Council",
                "City Hall, 64 Victoria Street, London SW1E 6QP", "Westminster City Council",
                List.<String[]>of(new String[] { "## Council Tax Bill 2024/25", "", "Account Reference: 12345678",
                        "Property Band: D", "", "---", "Mr John W Smith", "Flat 4, 89 Victoria Road", "London SW1P 2PE",
                        "", "---", "**Your Council Tax for 2024/25**", "",
                        "Westminster City Council               1,021.95",
                        "Greater London Authority                 471.40", "---",
                        "Gross Amount                           1,493.35", "",
                        "Less: 25% Single Person Discount        -373.34", "", "---",
                        "**Annual Amount Due: GBP 1,120.01**", "", "Monthly instalments (10 payments):        112.00",
                        "Due on the 1st of each month, April to January", "",
                        "Your Direct Debit is set up to collect these payments." })));

        // ==================== VISA SPECIFIC ====================

        CONTENT_TEMPLATES.put(DocumentType.CERTIFICATE_OF_SPONSORSHIP,
                new ContentTemplate(null, null, null, List.<String[]>of(new String[] { "## Certificate of Sponsorship",
                        "", "Reference Number: T2G7A1B2C3D4E5F6", "", "---", "Sponsor Details",
                        "  Name: ABC Technology Ltd", "  Sponsor Licence Number: ABCD1234",
                        "  Address: 100 Tech Park, London EC2A 4NE", "", "Worker Details", "  Name: JOHN WILLIAM SMITH",
                        "  Date of Birth: 15/03/1985", "  Nationality: INDIAN", "", "---", "Job Details",
                        "  Job Title: Senior Software Engineer", "  SOC Code: 2136", "  Hours per week: 37.5",
                        "  Salary: GBP 54,000 per annum", "", "Start Date: 01 February 2024", "",
                        "This COS was assigned on: 15 January 2024", "Valid until: 15 April 2024" })));

        CONTENT_TEMPLATES.put(DocumentType.TUBERCULOSIS_TEST_CERTIFICATE,
                new ContentTemplate(null, null, "IOM - TB Testing",
                        List.<String[]>of(new String[] { "## Tuberculosis Test Certificate", "",
                                "Certificate Number: TB2024-IN-123456", "", "---", "Patient Details",
                                "  Full Name: JOHN WILLIAM SMITH", "  Date of Birth: 15 March 1985",
                                "  Passport Number: L1234567", "  Nationality: Indian", "", "Test Details",
                                "  Test Date: 10 January 2024", "  Test Centre: IOM New Delhi",
                                "  Test Type: Chest X-Ray", "", "---", "**Result: NO EVIDENCE OF TUBERCULOSIS**", "",
                                "This certificate is valid for 6 months from the", "date of the X-ray examination.", "",
                                "Valid Until: 10 July 2024", "", "---", "Certifying Physician: Dr. A. Kumar",
                                "IOM Panel Physician Registration: IOM-IN-2024-001" })));

        CONTENT_TEMPLATES.put(DocumentType.LIFE_IN_UK_TEST_CERTIFICATE, new ContentTemplate("Life in the UK Test", null,
                "Home Office",
                List.<String[]>of(new String[] { "## Life in the United Kingdom Test", "## PASS NOTIFICATION LETTER",
                        "", "Test Reference: LITUK2024-123456", "Test Date: 5 January 2024", "", "---",
                        "Candidate Details", "  Name: JOHN WILLIAM SMITH", "  Date of Birth: 15/03/1985", "", "---",
                        "**Test Result: PASS**", "", "This letter confirms that the above named candidate",
                        "has passed the Life in the United Kingdom Test.", "",
                        "This result is valid indefinitely and can be used",
                        "as evidence for settlement (indefinite leave to remain)", "or naturalisation applications.",
                        "", "---", "Important: Keep this letter safe. You may be asked",
                        "to provide it as evidence for your application.", "",
                        "Verification: This result can be verified at", "www.gov.uk/life-in-uk-test-pass" })));

        // ==================== QUALIFICATION DOCUMENTS ====================

        CONTENT_TEMPLATES.put(DocumentType.DEGREE_CERTIFICATE, new ContentTemplate("UNIVERSITY OF LONDON",
                "Senate House, Malet Street, London WC1E 7HU", null,
                List.<String[]>of(new String[] { "", "", "The Chancellor, Masters and Scholars of the",
                        "University of London hereby certify that", "", "---", "**JOHN WILLIAM SMITH**", "",
                        "having satisfied the Examiners was admitted to the Degree of", "", "**BACHELOR OF SCIENCE**",
                        "**with Honours in Computer Science**", "", "**Class: First Class Honours**", "",
                        "on the Fifteenth day of July", "Two Thousand and Seven", "", "---", "",
                        "Given under the Common Seal of the University", "", "Vice-Chancellor: _______________", "",
                        "Certificate Number: 2007/CS/12345" })));

        CONTENT_TEMPLATES.put(DocumentType.ACADEMIC_TRANSCRIPT, new ContentTemplate("UNIVERSITY OF LONDON",
                "Senate House, Malet Street, London WC1E 7HU", "Official Transcript",
                List.of(new String[] { "## OFFICIAL ACADEMIC TRANSCRIPT", "", "Student Name: JOHN WILLIAM SMITH",
                        "Student ID: 2004-CS-5678", "Programme: BSc Computer Science", "Award: First Class Honours",
                        "Award Date: 15 July 2007", "", "---", "**Year 1 (2004-2005)**", "",
                        "Module                              Credits  Grade",
                        "  Introduction to Programming          20      A",
                        "  Mathematics for Computing            20      A",
                        "  Computer Systems                     20      B+",
                        "  Database Systems                     20      A",
                        "  Web Technologies                     20      A-",
                        "  Professional Skills                  20      B+", "", "Year Average: 72% (First Class)" },
                        new String[] { "**Year 2 (2005-2006)**", "",
                                "Module                              Credits  Grade",
                                "  Algorithms and Data Structures       20      A",
                                "  Software Engineering                 20      A-",
                                "  Operating Systems                    20      B+",
                                "  Networks and Security                20      A",
                                "  Artificial Intelligence              20      A",
                                "  Group Project                        20      A", "",
                                "Year Average: 74% (First Class)", "", "---", "**Year 3 (2006-2007)**", "",
                                "Module                              Credits  Grade",
                                "  Advanced Programming                 20      A",
                                "  Machine Learning                     20      A",
                                "  Distributed Systems                  20      A-",
                                "  Final Year Project                   40      A",
                                "  Elective: Cloud Computing            20      A", "",
                                "Year Average: 78% (First Class)", "",
                                "**Overall Classification: First Class Honours**" })));

        // ==================== RELATIONSHIP DOCUMENTS ====================

        CONTENT_TEMPLATES.put(DocumentType.SPONSOR_PASSPORT,
                new ContentTemplate(null, null, null,
                        List.<String[]>of(new String[] { "UNITED KINGDOM OF GREAT BRITAIN", "AND NORTHERN IRELAND", "",
                                "## PASSPORT", "", "Type: P", "Code: GBR", "---", "Surname / Nom", "  SMITH", "",
                                "Given Names / Prenoms", "  EMMA LOUISE", "", "Nationality / Nationalite",
                                "  BRITISH CITIZEN", "", "Date of Birth / Date de naissance", "  22 JUN 1988", "",
                                "Sex / Sexe           Place of Birth", "  F                    MANCHESTER", "",
                                "Date of Issue        Authority", "  10 MAR 2021         IPS", "", "Date of Expiry",
                                "  10 MAR 2031", "", "Passport No / No de passeport", "  544991125" })));

        // ==================== VISITOR DOCUMENTS ====================

        CONTENT_TEMPLATES.put(DocumentType.INVITATION_LETTER,
                new ContentTemplate(null, null, null, List.<String[]>of(new String[] { "45 Rose Gardens", "London",
                        "SW15 4RT", "", "10 January 2024", "", "## Letter of Invitation", "", "To Whom It May Concern,",
                        "", "I am writing to invite my brother, Mr Raj Patel,", "to visit me in the United Kingdom.",
                        "", "---", "Visitor Details:", "  Name: RAJ KUMAR PATEL", "  Date of Birth: 15/08/1990",
                        "  Passport Number: L9876543", "  Relationship to me: Brother", "", "Visit Details:",
                        "  Proposed arrival: 1 March 2024", "  Proposed departure: 21 March 2024",
                        "  Duration: 3 weeks", "  Purpose: Family visit and sightseeing", "",
                        "I will provide accommodation at my address above", "and cover all expenses during his stay.",
                        "", "---", "Host Details:", "  Name: Priya Patel", "  Immigration Status: British Citizen",
                        "  Occupation: Pharmacist", "", "Yours faithfully,", "Priya Patel" })));

        CONTENT_TEMPLATES.put(DocumentType.HOTEL_BOOKING_CONFIRMATION,
                new ContentTemplate("Booking.com", null, "Booking.com B.V.",
                        List.<String[]>of(new String[] { "## Booking Confirmation", "",
                                "Confirmation Number: 1234567890", "PIN Code: 5678", "", "---", "Guest: Mr John Smith",
                                "Email: john.smith@email.com", "", "**Hotel Details**",
                                "  Premier Inn London City Tower Hill", "  22-24 Prescot Street", "  London E1 8BB",
                                "  United Kingdom", "", "---", "Check-in: Saturday, 15 March 2024 (from 15:00)",
                                "Check-out: Saturday, 22 March 2024 (until 12:00)", "Duration: 7 nights", "",
                                "Room: 1 x Double Room", "Guests: 1 adult", "", "---", "**Total Price: GBP 847.00**",
                                "(including VAT)", "", "Payment: Pay at property",
                                "Cancellation: Free cancellation until 13 March 2024" })));

        CONTENT_TEMPLATES.put(DocumentType.FLIGHT_BOOKING,
                new ContentTemplate("British Airways", null, "British Airways Plc",
                        List.<String[]>of(new String[] { "## E-Ticket Receipt", "", "Booking Reference: ABC123",
                                "E-Ticket Number: 125-1234567890", "", "---", "Passenger: MR JOHN WILLIAM SMITH", "",
                                "**Outbound Flight**", "  Flight: BA116", "  Date: Saturday, 15 March 2024",
                                "  Route: Delhi (DEL) to London Heathrow (LHR)", "  Departure: 08:30 (local time)",
                                "  Arrival: 13:30 (local time)", "  Class: Economy", "  Seat: 24A (Window)", "",
                                "**Return Flight**", "  Flight: BA117", "  Date: Saturday, 22 March 2024",
                                "  Route: London Heathrow (LHR) to Delhi (DEL)", "  Departure: 21:15 (local time)",
                                "  Arrival: 11:15+1 (local time)", "  Class: Economy", "  Seat: 24A (Window)", "",
                                "---", "Total Fare: GBP 642.00", "Status: CONFIRMED" })));

        // Add more document types as needed...
        // For brevity, we'll add a generic handler for types not explicitly defined
    }

}
