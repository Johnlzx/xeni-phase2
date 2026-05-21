package com.cosxai.legalcase.util;

import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.apache.tika.sax.ToHTMLContentHandler;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Email parser implemented with Apache Tika for .eml ingestion.
 */
@Component
public class EmailMimeParser {

    private static final AutoDetectParser PARSER = new AutoDetectParser();

    /**
     * Parse raw RFC822 bytes into a structured {@link EmailParseResult}.
     */
    public EmailParseResult parse(byte[] rawMessage) throws IOException {
        Objects.requireNonNull(rawMessage, "rawMessage must not be null");

        Metadata metadata = new Metadata();
        String plainText = parseBody(rawMessage, new BodyContentHandler(-1), metadata);
        String htmlText = parseHtml(rawMessage);

        String subject = firstNonBlank(metadata, TikaCoreProperties.SUBJECT.getName(),
                TikaCoreProperties.TITLE.getName(), "Subject", "subject");
        String from = firstNonBlank(metadata, Metadata.MESSAGE_FROM);
        List<String> to = readAddressList(metadata, Metadata.MESSAGE_TO);
        List<String> cc = readAddressList(metadata, Metadata.MESSAGE_CC);

        Map<String, String> headers = buildHeaderMap(subject, from, to, cc, firstNonBlank(metadata, "Date", "date"));

        return new EmailParseResult(subject, from, to, cc, plainText, htmlText, List.of(), headers);
    }

    private String parseBody(byte[] rawMessage, BodyContentHandler handler, Metadata metadata) throws IOException {
        try (InputStream inputStream = new ByteArrayInputStream(rawMessage)) {
            PARSER.parse(inputStream, handler, metadata, new ParseContext());
            String text = handler.toString();
            return text != null ? text.trim() : "";
        }
        catch (TikaException | SAXException e) {
            throw new IOException("Failed to parse email body", e);
        }
    }

    private String parseHtml(byte[] rawMessage) {
        try (InputStream inputStream = new ByteArrayInputStream(rawMessage)) {
            ToHTMLContentHandler htmlHandler = new ToHTMLContentHandler();
            PARSER.parse(inputStream, htmlHandler, new Metadata(), new ParseContext());
            String html = htmlHandler.toString();
            return html != null && !html.isBlank() ? html : null;
        }
        catch (IOException | TikaException | SAXException e) {
            return null;
        }
    }

    private List<String> readAddressList(Metadata metadata, String key) {
        String[] values = metadata.getValues(key);
        if (values == null || values.length == 0) {
            String single = metadata.get(key);
            if (single == null || single.isBlank()) {
                return List.of();
            }
            values = new String[] { single };
        }

        return Arrays.stream(values)
            .flatMap(value -> Arrays.stream(value.split(",")))
            .map(String::trim)
            .filter(v -> !v.isEmpty())
            .collect(Collectors.toList());
    }

    private String firstNonBlank(Metadata metadata, String... keys) {
        for (String key : keys) {
            if (key == null) {
                continue;
            }
            String value = metadata.get(key);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private Map<String, String> buildHeaderMap(String subject, String from, List<String> to, List<String> cc,
            String date) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (subject != null) {
            headers.put("subject", subject);
        }
        if (from != null) {
            headers.put("from", from);
        }
        if (!to.isEmpty()) {
            headers.put("to", String.join(", ", to));
        }
        if (!cc.isEmpty()) {
            headers.put("cc", String.join(", ", cc));
        }
        if (date != null) {
            headers.put("date", date);
        }
        return headers;
    }

    public record EmailParseResult(String subject, String from, List<String> to, List<String> cc, String plainText,
            String htmlText, List<AttachmentMetadata> attachments, Map<String, String> headers) {
    }

    public record AttachmentMetadata(String fileName, String contentType, Long size) {
    }

}
