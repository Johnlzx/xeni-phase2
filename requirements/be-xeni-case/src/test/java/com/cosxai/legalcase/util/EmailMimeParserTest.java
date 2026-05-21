package com.cosxai.legalcase.util;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class EmailMimeParserTest {

    private final EmailMimeParser parser = new EmailMimeParser();

    @Test
    void parsePlainTextEmail() throws IOException {
        String eml = String.join("\r\n", "From: Sender Example <sender@example.com>", "To: recipient@example.com",
                "Cc: carbon@example.com", "Subject: Test Email", "MIME-Version: 1.0",
                "Content-Type: text/plain; charset=UTF-8", "", "Hello profile team,",
                "This email should populate the applicant details.", "Cheers");

        EmailMimeParser.EmailParseResult result = parser.parse(eml.getBytes(StandardCharsets.UTF_8));

        assertThat(result.subject()).isEqualTo("Test Email");
        assertThat(result.from()).contains("sender@example.com");
        assertThat(result.to()).containsExactly("recipient@example.com");
        assertThat(result.cc()).containsExactly("carbon@example.com");
        assertThat(result.plainText()).contains("Hello profile team");
        assertThat(result.attachments()).isEmpty();
    }

}
