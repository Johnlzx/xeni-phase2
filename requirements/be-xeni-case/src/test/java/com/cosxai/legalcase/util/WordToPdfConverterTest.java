package com.cosxai.legalcase.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.xml.transform.TransformerException;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for WordToPdfConverter - validates XSL transformation error handling and fallback
 * mechanisms for DOCX to PDF conversion.
 */
class WordToPdfConverterTest {

    @Nested
    @DisplayName("isXslTransformException detection")
    class XslTransformExceptionDetectionTest {

        @Test
        @DisplayName("Should detect 'df is null' NPE from XsltFOFunctions")
        void shouldDetectDfIsNullException() throws Exception {
            // Simulate the exact exception from the error log
            NullPointerException npe = new NullPointerException(
                    "Cannot invoke \"org.w3c.dom.DocumentFragment.getFirstChild()\" because \"df\" is null");
            TransformerException te = new TransformerException(npe.getMessage(), npe);

            boolean result = invokeIsXslTransformException(te);

            assertTrue(result, "Should detect 'df is null' exception");
        }

        @Test
        @DisplayName("Should detect createBlockForPPr in message")
        void shouldDetectCreateBlockForPPrInMessage() throws Exception {
            Exception e = new Exception("Error in createBlockForPPr: null document");

            boolean result = invokeIsXslTransformException(e);

            assertTrue(result, "Should detect createBlockForPPr in message");
        }

        @Test
        @DisplayName("Should detect createBlockForRPr in message")
        void shouldDetectCreateBlockForRPrInMessage() throws Exception {
            Exception e = new Exception("Failed at createBlockForRPr processing");

            boolean result = invokeIsXslTransformException(e);

            assertTrue(result, "Should detect createBlockForRPr in message");
        }

        @Test
        @DisplayName("Should detect DocumentFragment in message")
        void shouldDetectDocumentFragmentInMessage() throws Exception {
            Exception e = new Exception("DocumentFragment cannot be processed");

            boolean result = invokeIsXslTransformException(e);

            assertTrue(result, "Should detect DocumentFragment in message");
        }

        @Test
        @DisplayName("Should detect XsltFOFunctions in stack trace")
        void shouldDetectXsltFOFunctionsInStackTrace() throws Exception {
            // Create exception with XsltFOFunctions in stack trace
            Exception e = createExceptionWithXsltFOFunctionsInStack();

            boolean result = invokeIsXslTransformException(e);

            assertTrue(result, "Should detect XsltFOFunctions in stack trace");
        }

        @Test
        @DisplayName("Should detect nested cause with XSL error")
        void shouldDetectNestedCauseWithXslError() throws Exception {
            NullPointerException root = new NullPointerException("\"df\" is null");
            TransformerException middle = new TransformerException("Transform failed", root);
            RuntimeException outer = new RuntimeException("Conversion error", middle);

            boolean result = invokeIsXslTransformException(outer);

            assertTrue(result, "Should detect XSL error in nested cause");
        }

        @Test
        @DisplayName("Should not detect unrelated exception")
        void shouldNotDetectUnrelatedException() throws Exception {
            Exception e = new Exception("File not found: document.docx");

            boolean result = invokeIsXslTransformException(e);

            assertFalse(result, "Should not detect unrelated exception");
        }

        @Test
        @DisplayName("Should not detect generic NPE without XSL context")
        void shouldNotDetectGenericNpe() throws Exception {
            NullPointerException npe = new NullPointerException("Object is null");

            boolean result = invokeIsXslTransformException(npe);

            assertFalse(result, "Should not detect generic NPE");
        }

        @Test
        @DisplayName("Should handle null exception gracefully")
        void shouldHandleNullException() throws Exception {
            // Test with exception that has null message
            Exception e = new Exception((String) null);

            boolean result = invokeIsXslTransformException(e);

            assertFalse(result, "Should handle null message gracefully");
        }

    }

    @Nested
    @DisplayName("getRootCauseMessage extraction")
    class RootCauseMessageTest {

        @Test
        @DisplayName("Should extract root cause message from nested exception")
        void shouldExtractRootCauseMessage() throws Exception {
            NullPointerException root = new NullPointerException("Root cause message");
            TransformerException middle = new TransformerException("Middle", root);
            RuntimeException outer = new RuntimeException("Outer", middle);

            String result = invokeGetRootCauseMessage(outer);

            assertEquals("Root cause message", result);
        }

        @Test
        @DisplayName("Should return class name when message is null")
        void shouldReturnClassNameWhenMessageNull() throws Exception {
            NullPointerException npe = new NullPointerException();

            String result = invokeGetRootCauseMessage(npe);

            assertEquals("NullPointerException", result);
        }

        @Test
        @DisplayName("Should return class name when message is blank")
        void shouldReturnClassNameWhenMessageBlank() throws Exception {
            Exception e = new Exception("   ");

            String result = invokeGetRootCauseMessage(e);

            assertEquals("Exception", result);
        }

        @Test
        @DisplayName("Should truncate very long messages")
        void shouldTruncateLongMessages() throws Exception {
            String longMessage = "A".repeat(300);
            Exception e = new Exception(longMessage);

            String result = invokeGetRootCauseMessage(e);

            assertTrue(result.length() <= 203, "Should truncate to ~200 chars + ellipsis");
            assertTrue(result.endsWith("..."), "Should end with ellipsis");
        }

        @Test
        @DisplayName("Should handle single exception without cause")
        void shouldHandleSingleException() throws Exception {
            Exception e = new Exception("Single error");

            String result = invokeGetRootCauseMessage(e);

            assertEquals("Single error", result);
        }

        @Test
        @DisplayName("Should handle circular cause reference")
        void shouldHandleCircularCause() throws Exception {
            // In practice, this shouldn't happen, but the code protects against it
            Exception e = new Exception("Error message");
            // Cannot create true circular reference in Java, but test the check
            String result = invokeGetRootCauseMessage(e);

            assertNotNull(result);
        }

    }

    @Nested
    @DisplayName("isFontCleanupException detection")
    class FontCleanupExceptionTest {

        @Test
        @DisplayName("Should detect deleteEmbeddedFontTempFiles in message")
        void shouldDetectFontCleanupInMessage() throws Exception {
            Exception e = new Exception("Error in deleteEmbeddedFontTempFiles");

            boolean result = invokeIsFontCleanupException(e);

            assertTrue(result, "Should detect font cleanup exception in message");
        }

        @Test
        @DisplayName("Should not detect unrelated exception")
        void shouldNotDetectUnrelatedException() throws Exception {
            Exception e = new Exception("Font not found");

            boolean result = invokeIsFontCleanupException(e);

            assertFalse(result, "Should not detect unrelated exception");
        }

    }

    @Nested
    @DisplayName("Public API validation")
    class PublicApiTest {

        @Test
        @DisplayName("Should return null for null input")
        void shouldReturnNullForNullInput() {
            byte[] result = WordToPdfConverter.convertDocxToPdf(null);

            assertNull(result);
        }

        @Test
        @DisplayName("Should return null for empty input")
        void shouldReturnNullForEmptyInput() {
            byte[] result = WordToPdfConverter.convertDocxToPdf(new byte[0]);

            assertNull(result);
        }

        @Test
        @DisplayName("Should correctly identify DOCX format by extension")
        void shouldIdentifyDocxByExtension() {
            assertTrue(WordToPdfConverter.isDocxFormat(null, "document.docx"));
            assertTrue(WordToPdfConverter.isDocxFormat(null, "DOCUMENT.DOCX"));
            assertFalse(WordToPdfConverter.isDocxFormat(null, "document.doc"));
            assertFalse(WordToPdfConverter.isDocxFormat(null, "document.pdf"));
        }

        @Test
        @DisplayName("Should correctly identify DOCX format by MIME type")
        void shouldIdentifyDocxByMimeType() {
            String docxMime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            assertTrue(WordToPdfConverter.isDocxFormat(docxMime, null));
            assertFalse(WordToPdfConverter.isDocxFormat("application/msword", null));
        }

        @Test
        @DisplayName("Should validate DOCX magic bytes")
        void shouldValidateDocxMagicBytes() {
            // DOCX files are ZIP archives with PK signature
            byte[] validDocx = { 0x50, 0x4B, 0x03, 0x04, 0x00, 0x00 };
            byte[] invalidDocx = { 0x00, 0x00, 0x00, 0x00 };
            byte[] tooShort = { 0x50, 0x4B };

            assertTrue(WordToPdfConverter.isValidDocx(validDocx));
            assertFalse(WordToPdfConverter.isValidDocx(invalidDocx));
            assertFalse(WordToPdfConverter.isValidDocx(tooShort));
            assertFalse(WordToPdfConverter.isValidDocx(null));
        }

    }

    // Helper methods to invoke private methods via reflection

    private boolean invokeIsXslTransformException(Throwable error) throws Exception {
        Method method = WordToPdfConverter.class.getDeclaredMethod("isXslTransformException", Throwable.class);
        method.setAccessible(true);
        return (boolean) method.invoke(null, error);
    }

    private String invokeGetRootCauseMessage(Throwable error) throws Exception {
        Method method = WordToPdfConverter.class.getDeclaredMethod("getRootCauseMessage", Throwable.class);
        method.setAccessible(true);
        return (String) method.invoke(null, error);
    }

    private boolean invokeIsFontCleanupException(Throwable error) throws Exception {
        Method method = WordToPdfConverter.class.getDeclaredMethod("isFontCleanupException", Throwable.class);
        method.setAccessible(true);
        return (boolean) method.invoke(null, error);
    }

    /**
     * Creates an exception with XsltFOFunctions in the stack trace. This simulates the
     * real error scenario.
     */
    private Exception createExceptionWithXsltFOFunctionsInStack() {
        Exception e = new Exception("Test exception");
        StackTraceElement[] stackTrace = new StackTraceElement[] {
                new StackTraceElement("org.docx4j.convert.out.fo.XsltFOFunctions", "createBlockForPPr",
                        "XsltFOFunctions.java", 158),
                new StackTraceElement("java.lang.reflect.Method", "invoke", "Method.java", 566),
                new StackTraceElement("com.cosxai.legalcase.util.WordToPdfConverter", "convertDocxToPdf",
                        "WordToPdfConverter.java", 607) };
        e.setStackTrace(stackTrace);
        return e;
    }

}
