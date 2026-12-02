package pa.amp.registro_naves.constancia;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Component
public class CopiaConstanciaPdf {
    private static final Color VIOLETA = new Color(77, 55, 112);
    private static final Color FONDO = new Color(241, 236, 248);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss XXX")
            .withZone(ZoneId.of("America/Panama"));

    public byte[] marcar(byte[] original, long usuarioId, Instant instante, UUID referencia) {
        String descarga = "Usuario U-" + usuarioId + " | " + FECHA.format(instante);
        try (var documento = Loader.loadPDF(original);
             var fuente = PDDocument.class.getResourceAsStream(
                     "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf");
             var salida = new ByteArrayOutputStream()) {
            if (fuente == null) throw new IOException("Falta la fuente de la copia");
            var tipografia = PDType0Font.load(documento, fuente);
            for (PDPage pagina : documento.getPages()) {
                marcarPagina(documento, pagina, tipografia, descarga, referencia);
            }
            documento.save(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar la copia de consulta", e);
        }
    }

    private static void marcarPagina(PDDocument documento, PDPage pagina, PDType0Font fuente,
            String descarga, UUID referencia) throws IOException {
        var area = pagina.getCropBox();
        float izquierda = area.getLowerLeftX(), abajo = area.getLowerLeftY();
        float centroX = izquierda + area.getWidth() / 2;
        float centroY = abajo + area.getHeight() / 2;
        try (var capa = new PDPageContentStream(documento, pagina, PDPageContentStream.AppendMode.APPEND,
                true, true)) {
            capa.saveGraphicsState();
            var transparencia = new PDExtendedGraphicsState();
            transparencia.setNonStrokingAlphaConstant(.25f);
            capa.setGraphicsStateParameters(transparencia);
            capa.setNonStrokingColor(VIOLETA);
            capa.transform(Matrix.getRotateInstance(Math.toRadians(32), centroX, centroY));
            String rotulo = "COPIA CONTROLADA";
            float ancho = fuente.getStringWidth(rotulo) * 34 / 1000;
            texto(capa, fuente, rotulo, 34, -ancho / 2, 0);
            capa.restoreGraphicsState();

            capa.setNonStrokingColor(FONDO);
            capa.addRect(izquierda + 36, abajo + 38, area.getWidth() - 72, 23);
            capa.fill();
            capa.setNonStrokingColor(VIOLETA);
            texto(capa, fuente, "COPIA DE CONSULTA | " + descarga, 8, izquierda + 44, abajo + 52);
            texto(capa, fuente, "Referencia " + referencia, 8, izquierda + 44, abajo + 42);
        }
    }

    private static void texto(PDPageContentStream capa, PDType0Font fuente, String valor,
            float tamano, float x, float y) throws IOException {
        capa.beginText();
        capa.setFont(fuente, tamano);
        capa.newLineAtOffset(x, y);
        capa.showText(valor);
        capa.endText();
    }
}
