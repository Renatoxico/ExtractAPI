package io.github.renatoxico.extract.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.renatoxico.extract.service.ExtractorService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Golden tests over synthetic documents that follow each bank's public layout (see fixtures/README.md).
 * Every fixture also goes through a real PDF render + PDFBox text extraction, the production path.
 */
class StatementParserFixturesTest {
    private final StatementParser parser = new StatementParser();

    @ParameterizedTest
    @ValueSource(strings = {
        "nubank-fatura", "nubank-extrato", "itau-fatura", "itau-extrato", "bradesco-extrato", "bb-fatura",
        "bb-extrato", "santander-fatura", "inter-extrato", "caixa-extrato", "c6-fatura"})
    void matchesGoldenFromTextAndFromPdf(String fixture) throws Exception {
        String text = read("/fixtures/" + fixture + "/statement.txt");
        JsonNode golden = new ObjectMapper().readTree(read("/fixtures/" + fixture + "/expected.json"));

        assertGolden(parser.parse(text), golden);
        assertGolden(parser.parse(roundTripThroughPdf(text)), golden);
    }

    private static void assertGolden(ParseResult result, JsonNode golden) {
        assertThat(result.bank().name()).isEqualTo(golden.get("bank").asText());
        assertThat(result.documentType().name()).isEqualTo(golden.get("documentType").asText());
        assertThat(result.reconciliation().status().name()).isEqualTo(golden.get("reconciliation").asText());
        assertThat(result.confidence().name()).isEqualTo(golden.get("confidence").asText());
        assertThat(result.ignoredIncome()).isEqualByComparingTo(golden.get("ignoredIncome").asText());
        JsonNode rows = golden.get("transactions");
        assertThat(result.transactions()).hasSize(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            ParsedTransaction tx = result.transactions().get(i);
            JsonNode expected = rows.get(i);
            assertThat(tx.date()).as("row %d date", i).isEqualTo(expected.get("date").asText());
            assertThat(tx.description()).as("row %d description", i).isEqualTo(expected.get("description").asText());
            assertThat(tx.amount()).as("row %d amount", i).isEqualByComparingTo(expected.get("amount").asText());
            assertThat(tx.kind().name()).as("row %d kind", i).isEqualTo(expected.get("kind").asText());
        }
    }

    /** Renders the text into a PDF with a standard font and extracts it again with production code. */
    private static String roundTripThroughPdf(String text) throws Exception {
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            pdf.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(pdf, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 8);
                content.newLineAtOffset(20, 770);
                for (String line : List.of(text.split("\n"))) {
                    // WinAnsi has no U+2212; banks that print it are covered by the text-only assertion.
                    content.showText(line.replace('−', '-'));
                    content.newLineAtOffset(0, -12);
                }
                content.endText();
            }
            pdf.save(bytes);
            return new ExtractorService().extractText(
                new MockMultipartFile("file", "synthetic.pdf", "application/pdf", bytes.toByteArray()));
        }
    }

    private String read(String resource) throws Exception {
        try (var in = getClass().getResourceAsStream(resource)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
