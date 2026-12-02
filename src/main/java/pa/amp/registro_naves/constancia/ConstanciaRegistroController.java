package pa.amp.registro_naves.constancia;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/naves/{naveId}/constancia")
public class ConstanciaRegistroController {
    private static final Logger LOG = LoggerFactory.getLogger(ConstanciaRegistroController.class);
    private final ConstanciaRegistroService servicio;
    private final CopiaConstanciaPdf copiaPdf;

    public ConstanciaRegistroController(ConstanciaRegistroService servicio, CopiaConstanciaPdf copiaPdf) {
        this.servicio = servicio;
        this.copiaPdf = copiaPdf;
    }

    @GetMapping
    public ResponseEntity<byte[]> descargar(@PathVariable Long naveId, Authentication autenticacion) {
        var archivo = servicio.descargar(naveId, autenticacion.getName());
        return pdf(archivo.contenido(), archivo.nombre(), archivo.hashSha256()).body(archivo.contenido());
    }

    @GetMapping("/consulta")
    public ResponseEntity<byte[]> descargarConsulta(@PathVariable Long naveId, Authentication autenticacion) {
        var original = servicio.descargar(naveId, autenticacion.getName());
        var fecha = Instant.now();
        var referencia = UUID.randomUUID();
        byte[] copia = copiaPdf.marcar(original.contenido(), original.usuarioId(), fecha, referencia);
        String hashCopia = ConstanciaRegistroService.hash(copia);
        LOG.info("constancia_copia_generada referencia={} naveId={} usuarioId={} fecha={} sha256Original={}",
                referencia, naveId, original.usuarioId(), fecha, original.hashSha256());
        return pdf(copia, "constancia-registro-" + naveId + "-consulta.pdf", hashCopia)
                .header("X-Original-SHA256", original.hashSha256())
                .header("X-Referencia-Descarga", referencia.toString()).body(copia);
    }

    private static ResponseEntity.BodyBuilder pdf(byte[] contenido, String nombre, String hash) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .contentLength(contenido.length).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nombre).build().toString())
                .header("X-Content-SHA256", hash);
    }
}
