package pa.amp.registro_naves.constancia;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CopiaConstanciaPdfTest {
    @Test
    void marcaTodasLasPaginasSinTocarElOriginal() throws Exception {
        byte[] original;
        try (var documento = new PDDocument(); var salida = new ByteArrayOutputStream()) {
            documento.addPage(new PDPage(PDRectangle.A4));
            documento.addPage(new PDPage(PDRectangle.A4));
            documento.save(salida);
            original = salida.toByteArray();
        }

        byte[] respaldo = original.clone();
        var referencia = UUID.fromString("12345678-1234-4321-9876-123456789abc");
        byte[] copia = new CopiaConstanciaPdf().marcar(original, 42,
                Instant.parse("2026-12-01T15:30:45Z"), referencia);

        assertThat(original).isEqualTo(respaldo);
        assertThat(copia).isNotEqualTo(original);
        try (var documento = Loader.loadPDF(copia)) {
            assertThat(documento.getNumberOfPages()).isEqualTo(2);
            for (int pagina = 1; pagina <= documento.getNumberOfPages(); pagina++) {
                var extractor = new PDFTextStripper();
                extractor.setStartPage(pagina);
                extractor.setEndPage(pagina);
                assertThat(extractor.getText(documento)).contains(
                        "COPIA CONTROLADA", "COPIA DE CONSULTA", "Usuario U-42",
                        "01/12/2026 10:30:45 -05:00", referencia.toString());
            }
        }
    }
}
