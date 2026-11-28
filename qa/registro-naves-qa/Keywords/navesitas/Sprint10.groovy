package navesitas
import com.kms.katalon.core.testobject.ConditionType
import com.kms.katalon.core.testobject.RequestObject
import com.kms.katalon.core.testobject.ResponseObject
import com.kms.katalon.core.testobject.TestObjectProperty
import com.kms.katalon.core.testobject.FormDataBodyParameter
import com.kms.katalon.core.testobject.impl.HttpFormDataBodyContent

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream

class Sprint10 {

	static String ruta(def naveId) {
		return "/api/naves/${naveId}/patente-provisional"
	}

	static def consultar(String cookie, def naveId) {
		return Hu13.pedir(cookie, ruta(naveId))
	}

	static def detalle(String cookie, def naveId) {
		def r = consultar(cookie, naveId)
		assert r.getStatusCode() == 200
		return Hu13.json(r)
	}

	static def listar(String cookie, String estado = null) {
		String url = '/api/patentes-provisionales'
		if (estado != null) {
			url += '?estado=' + estado
		}
		return Hu13.pedir(cookie, url)
	}

	static def crear(String cookie, def naveId,
					 String procedencia = 'CONSTRUCCION') {
		return Hu13.pedir(cookie, ruta(naveId), [
			procedencia: procedencia
		])
	}

	static def agregarRequisito(String cookie, def naveId,
							   String nombre, String clase,
							   String motivo,
							   String tipoOrigen = null) {

		return Hu13.pedir(
			cookie,
			ruta(naveId) + '/requisitos',
			[
				nombre: nombre,
				clase: clase,
				motivo: motivo,
				tipoOrigen: tipoOrigen
			]
		)
	}

	static def confirmar(String cookie, def naveId,
						 boolean sinTecnicos,
						 String motivo) {

		return Hu13.pedir(
			cookie,
			ruta(naveId) + '/requisitos/confirmar',
			[
				sinTecnicosAdicionales: sinTecnicos,
				motivo: motivo
			]
		)
	}

	static def autorizarReutilizacion(String cookie, def naveId,
									 def requisitoId,
									 String tipoOrigen,
									 String motivo) {

		return Hu13.pedir(
			cookie,
			ruta(naveId) +
				"/requisitos/${requisitoId}/reutilizacion",
			[
				tipoOrigen: tipoOrigen,
				motivo: motivo
			]
		)
	}

	static def referenciar(String cookie, def naveId,
						   def requisitoId, def documentoId) {

		return Hu13.pedir(
			cookie,
			ruta(naveId) +
				"/requisitos/${requisitoId}/referenciar",
			[
				documentoId: documentoId
			]
		)
	}

	static def enviar(String cookie, def naveId) {
		return Hu13.pedir(
			cookie,
			ruta(naveId) + '/enviar',
			[:]
		)
	}

	static def revisar(String cookie, def naveId,
					   def evidenciaId, def envioId,
					   String decision,
					   String observacion = '') {

		return Hu13.pedir(
			cookie,
			ruta(naveId) +
				"/evidencias/${evidenciaId}/revision",
			[
				envioId: envioId,
				decision: decision,
				observacion: observacion
			]
		)
	}

	static def devolver(String cookie, def naveId,
						def envioId, String observacion) {

		return Hu13.pedir(
			cookie,
			ruta(naveId) + '/devolver',
			[
				envioId: envioId,
				observacion: observacion
			]
		)
	}

	static def aprobar(String cookie, def naveId,
					   def envioId) {

		return Hu13.pedir(
			cookie,
			ruta(naveId) + '/aprobar',
			[envioId: envioId]
		)
	}

	static def descargarPatente(String cookie, def naveId) {
		return Hu13.pedir(
			cookie,
			ruta(naveId) + '/archivo'
		)
	}

	static def descargarEvidencia(String cookie, def naveId,
								 def evidenciaId) {
		return Hu13.pedir(
			cookie,
			ruta(naveId) +
				"/evidencias/${evidenciaId}/archivo"
		)
	}
	// =====================================================
	// SPRINT 10 - PDF ficticios y carga multipart.
	// =====================================================
	
	// Escribe texto ASCII para construir el PDF.
	private static void pdfTexto(ByteArrayOutputStream salida,
								 String texto) {
		salida.write(texto.getBytes(StandardCharsets.US_ASCII))
	}
	
	// Escapa caracteres especiales de un texto PDF.
	private static String escaparPdf(String texto) {
		return texto
			.replace('\\', '\\\\')
			.replace('(', '\\(')
			.replace(')', '\\)')
	}
	
	// Genera un PDF real de una pagina, sin dependencias
	// externas. Contiene exclusivamente datos ficticios.
	static File generarPdf(String descripcion) {
		
			// Mantener el contenido en ASCII para que los
			// offsets del PDF coincidan con sus bytes reales.
			String texto = (descripcion ?: 'Documento QA')
				.replaceAll('[^\\x20-\\x7E]', ' ')
				.replace('\\', '\\\\')
				.replace('(', '\\(')
				.replace(')', '\\)')
		
			String contenido =
				'BT\n' +
				'/F1 14 Tf\n' +
				'50 760 Td\n' +
				'(SIMULACION ACADEMICA - SIN VALIDEZ OFICIAL) Tj\n' +
				'0 -40 Td\n' +
				'/F1 11 Tf\n' +
				'(' + texto + ') Tj\n' +
				'0 -30 Td\n' +
				'(DOCUMENTO FICTICIO PARA QA - SPRINT 10) Tj\n' +
				'ET\n'
		
			List objetos = [
				'<< /Type /Catalog /Pages 2 0 R >>',
		
				'<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
		
				'<< /Type /Page /Parent 2 0 R ' +
				'/MediaBox [0 0 595 842] ' +
				'/Resources << /Font << /F1 4 0 R >> >> ' +
				'/Contents 5 0 R >>',
		
				'<< /Type /Font /Subtype /Type1 ' +
				'/BaseFont /Helvetica >>',
		
				'<< /Length ' + contenido.length() + ' >>\n' +
				'stream\n' +
				contenido +
				'endstream'
			]
		
			ByteArrayOutputStream salida =
				new ByteArrayOutputStream()
		
			List offsets = [0]
		
			def escribir = { String valor ->
				byte[] datos = valor.getBytes('US-ASCII')
				salida.write(datos, 0, datos.length)
			}
		
			escribir('%PDF-1.4\n')
		
			for (int i = 0; i < objetos.size(); i++) {
		
				offsets.add(salida.size())
		
				escribir(
					(i + 1) + ' 0 obj\n' +
					objetos[i] + '\n' +
					'endobj\n'
				)
			}
		
			int inicioXref = salida.size()
		
			escribir('xref\n')
			escribir('0 ' + (objetos.size() + 1) + '\n')
			escribir('0000000000 65535 f \n')
		
			for (int i = 1; i < offsets.size(); i++) {
		
				escribir(
					String.format(
						'%010d 00000 n \n',
						offsets[i]
					)
				)
			}
		
			escribir('trailer\n')
			escribir(
				'<< /Size ' + (objetos.size() + 1) +
				' /Root 1 0 R >>\n'
			)
			escribir('startxref\n')
			escribir(inicioXref.toString() + '\n')
			escribir('%%EOF\n')
		
			File archivo = File.createTempFile(
				's10-qa-',
				'.pdf'
			)
		
			FileOutputStream destino =
				new FileOutputStream(archivo)
		
			try {
				destino.write(salida.toByteArray())
			} finally {
				destino.close()
			}
		
			return archivo
		}
	
	// Calcula el SHA-256 de un archivo local.
		static String sha256(File archivo) {
			
				byte[] datos = java.nio.file.Files.readAllBytes(
					archivo.toPath()
				)
			
				byte[] resumen = java.security.MessageDigest
					.getInstance('SHA-256')
					.digest(datos)
			
				return resumen.encodeHex().toString()
			}
	
	// Carga un PDF de patente provisional.
	// Reutiliza Http.enviar para manejar CSRF.
	static def cargarPdf(String cookie,
						 def naveId,
						 def requisitoId,
						 File archivo) {
	
		assert cookie != null
		assert archivo != null && archivo.isFile()
	
		RequestObject peticion =
			new RequestObject('S10_cargar_pdf')
	
		peticion.setRestUrl(
			Hu13.BASE +
			ruta(naveId) +
			"/requisitos/${requisitoId}/archivo"
		)
	
		peticion.setRestRequestMethod('POST')
	
		def cuerpo = new HttpFormDataBodyContent([
			new FormDataBodyParameter(
				'archivo',
				archivo.absolutePath,
				FormDataBodyParameter.PARAM_TYPE_FILE
			)
		])
	
		peticion.setHttpHeaderProperties([
			new TestObjectProperty(
				'Cookie',
				ConditionType.EQUALS,
				cookie
			),
			new TestObjectProperty(
				'Content-Type',
				ConditionType.EQUALS,
				cuerpo.getContentType()
			)
		])
	
		peticion.setBodyContent(cuerpo)
	
		return Http.enviar(peticion)
	}
	// =====================================================
	// Preparar una nave con registro aprobado.
	// Reutilizable en los Test Cases del Sprint 10.
	// =====================================================
	
	static def prepararNaveAprobada(String agente, String dgmm) {
	
		// Crear nave con ITC y SMC no aplicables.
		def naveId = Hu13.nave(agente, [
			tipo: 'CARGA',
			servicio: 'INTERNACIONAL',
			eslora: 23.99,
			tonelajeBruto: 499
		])
	
		assert naveId != null
	
		// Registrar propietario y agente residente.
		Hu13.preparar(agente, naveId)
	
		// Cargar documentos obligatorios del registro.
		Hu13.cargar(agente, naveId, 'CERTIFICADO_PROPIEDAD')
		Hu13.cargar(agente, naveId, 'PODER_NOTARIAL')
	
		// Admitir tramite.
		def admision = Hu13.accion(dgmm, naveId, 'ADMITIR')
	
		assert admision.getStatusCode() == 200 :
			'No se pudo admitir el registro.'
	
		// Obtener documentos vigentes.
		def respuesta = Hu13.pedir(
			dgmm,
			"/api/naves/${naveId}/documentos"
		)
	
		assert respuesta.getStatusCode() == 200
	
		def documentos = Hu13.json(respuesta)
	
		['CERTIFICADO_PROPIEDAD', 'PODER_NOTARIAL'].each { tipo ->
	
			def candidatos = documentos.findAll { d ->
				d.tipo == tipo &&
				d.estado == 'PENDIENTE' &&
				d.vigente != false
			}
	
			assert candidatos.size() == 1 :
				"No se encontro el documento pendiente ${tipo}."
	
			def revision = Hu13.pedir(
				dgmm,
				"/api/naves/${naveId}/documentos/${candidatos[0].id}/revision",
				[
					decision: 'APROBAR',
					observacion: 'Aprobacion de prueba Sprint 10'
				]
			)
	
			assert revision.getStatusCode() == 200 :
				"No se pudo aprobar el documento ${tipo}."
	
			assert Hu13.json(revision).estado == 'APROBADO'
		}
	
		// Aprobar el tramite.
		def aprobacion = Hu13.accion(
			dgmm,
			naveId,
			'APROBAR'
		)
	
		assert aprobacion.getStatusCode() == 200 :
			'No se pudo aprobar el registro.'
	
		// Verificar la habilitacion real.
		def patente = detalle(agente, naveId)
	
		assert patente.habilitada == true :
			"La patente no esta habilitada: ${patente.motivo}"
	
		assert patente.solicitud == null
	
		return naveId
	}
}
