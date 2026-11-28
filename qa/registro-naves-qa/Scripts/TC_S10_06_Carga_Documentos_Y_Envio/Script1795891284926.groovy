import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

import java.nio.file.Files
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

// =====================================================
// S10_06 - Carga de documentos y primer envio.
// Nueve escenarios agrupados.
// =====================================================

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')

assert agente != null
assert dgmm != null

int aprobados = 0

List<File> temporales = []

// Permite almacenar los archivos para eliminarlos
// al finalizar, incluso si alguna prueba falla.
def crearPdf = { String descripcion ->

	File archivo = S.generarPdf(descripcion)

	temporales.add(archivo)

	return archivo
}

// Descarga los bytes originales de una evidencia.
def descargarBytes = { String cookie,
					   def naveId,
					   def evidenciaId ->

	File temporal = File.createTempFile(
		's10-descarga-',
		'.pdf'
	)

	try {

		def respuesta = S.descargarEvidencia(
			cookie,
			naveId,
			evidenciaId
		)

		WS.verifyResponseStatusCode(respuesta, 200)

		assert respuesta.getContentType()
			?.toLowerCase()
			?.contains('application/pdf') :
			'La descarga no tiene Content-Type PDF.'

		respuesta.writeResponseBodyToFile(
			temporal.absolutePath
		)

		byte[] bytes = Files.readAllBytes(
			temporal.toPath()
		)

		String hash = MessageDigest
			.getInstance('SHA-256')
			.digest(bytes)
			.encodeHex()
			.toString()

		String hashServidor = respuesta.getHeaderField(
			'X-Content-SHA256'
		)

		assert hashServidor?.equalsIgnoreCase(hash) :
			'El hash de la descarga no coincide.'

		return [
			bytes: bytes,
			hash: hash
		]

	} finally {

		temporal.delete()
	}
}

try {

	// =================================================
	// ESCENARIO 01 - Preparar nave y crear borrador.
	// =================================================

	def naveId = S.prepararNaveAprobada(
		agente,
		dgmm
	)

	def creacion = S.crear(
		agente,
		naveId,
		'CONSTRUCCION'
	)

	WS.verifyResponseStatusCode(creacion, 201)

	def borrador = H.json(creacion)

	assert borrador.solicitud.estado == 'BORRADOR'
	assert borrador.solicitud.procedencia == 'CONSTRUCCION'
	assert borrador.requisitos.size() == 4

	KeywordUtil.logInfo(
		"S10_06_01 APROBADO | Nave=${naveId} " +
		"| Solicitud=${borrador.solicitud.id}"
	)

	aprobados++

	// =================================================
	// ESCENARIO 02 - Requisito tecnico y confirmacion.
	// =================================================

	def requisitoNuevo = S.agregarRequisito(
		dgmm,
		naveId,
		'Certificado ficticio de seguridad',
		'TECNICO',
		'Documento tecnico de prueba Sprint 10'
	)

	WS.verifyResponseStatusCode(requisitoNuevo, 200)

	def confirmacion = S.confirmar(
		dgmm,
		naveId,
		false,
		'Catalogo tecnico revisado para simulacion QA.'
	)

	WS.verifyResponseStatusCode(confirmacion, 200)

	def configurado = S.detalle(dgmm, naveId)

	assert configurado.requisitos.size() == 5

	assert configurado.solicitud.requisitosConfirmados == true

	KeywordUtil.logInfo(
		'S10_06_02 APROBADO | Cinco requisitos confirmados.'
	)

	aprobados++

	// =================================================
	// ESCENARIO 03 - Envio prematuro rechazado.
	// =================================================

	def prematuro = S.enviar(
		agente,
		naveId
	)

	WS.verifyResponseStatusCode(prematuro, 409)

	assert S.detalle(agente, naveId)
		.solicitud.estado == 'BORRADOR'

	KeywordUtil.logInfo(
		'S10_06_03 APROBADO | HTTP 409 sin archivos.'
	)

	aprobados++

	// =================================================
	// Identificar requisitos reales y sus IDs.
	// =================================================

	def detalle = S.detalle(agente, naveId)

	Map requisitos = detalle.requisitos.collectEntries {
		[(it.codigo): it]
	}

	List<String> codigosBase = [
		'DESIGNACION_RESIDENTE',
		'PROCEDENCIA',
		'CUMPLIMIENTO',
		'PAGO_SIMULADO'
	]

	codigosBase.each { codigo ->
		assert requisitos.containsKey(codigo) :
			"Falta el requisito ${codigo}."
	}

	def tecnico = detalle.requisitos.find {
		it.clase == 'TECNICO'
	}

	assert tecnico != null

	// =================================================
	// ESCENARIO 04 - Archivo con formato invalido.
	// =================================================

	File invalido = File.createTempFile(
		's10-invalido-',
		'.txt'
	)

	temporales.add(invalido)

	invalido.setText(
		'ESTE ARCHIVO NO ES UN DOCUMENTO PDF',
		'UTF-8'
	)

	def respuestaInvalida = S.cargarPdf(
		agente,
		naveId,
		requisitos.DESIGNACION_RESIDENTE.id,
		invalido
	)

	int estadoInvalido = respuestaInvalida.getStatusCode()

	// Se acepta la respuesta de rechazo de formato
	// según la configuración HTTP de excepciones.
	assert estadoInvalido in [400, 415] :
		"El archivo invalido fue respondido con HTTP " +
		estadoInvalido

	def posteriorInvalido = S.detalle(
		agente,
		naveId
	)

	def requisitoSinArchivo = posteriorInvalido.requisitos.find {
		it.codigo == 'DESIGNACION_RESIDENTE'
	}

	assert requisitoSinArchivo.evidenciaId == null :
		'Se almaceno un archivo que no es PDF.'

	KeywordUtil.logInfo(
		"S10_06_04 APROBADO | Formato invalido " +
		"rechazado con HTTP ${estadoInvalido}"
	)

	aprobados++

	// =================================================
	// ESCENARIO 05 - Archivo superior a 10 MiB.
	// =================================================

	File grande = File.createTempFile(
		's10-grande-',
		'.pdf'
	)

	temporales.add(grande)

	// Se genera un archivo que supera el limite.
	// No es necesario crear contenido sensible.
	def salida = new FileOutputStream(grande)

	try {

		salida.write(
			'%PDF-1.4\n'.getBytes(
				StandardCharsets.US_ASCII
			)
		)

		byte[] bloque = new byte[1024 * 1024]

		for (int i = 0; i < 11; i++) {
			salida.write(bloque)
		}

	} finally {
		salida.close()
	}

	assert grande.length() > 10L * 1024 * 1024

	def respuestaGrande = S.cargarPdf(
		agente,
		naveId,
		requisitos.DESIGNACION_RESIDENTE.id,
		grande
	)

	int estadoGrande = respuestaGrande.getStatusCode()

	assert estadoGrande in [400, 413] :
		"El archivo grande no fue rechazado " +
		"correctamente. HTTP=${estadoGrande}"

	assert S.detalle(agente, naveId)
		.requisitos.find {
			it.codigo == 'DESIGNACION_RESIDENTE'
		}.evidenciaId == null

	KeywordUtil.logInfo(
		"S10_06_05 APROBADO | Archivo mayor a 10 MiB " +
		"rechazado con HTTP ${estadoGrande}"
	)

	aprobados++

	// =================================================
	// ESCENARIO 06 - Cargar cuatro documentos base.
	// =================================================

	Map<String, File> archivos = [:]

	Map<String, String> descripciones = [
		DESIGNACION_RESIDENTE:
			'Designacion ficticia del agente residente',

		PROCEDENCIA:
			'Certificado ficticio de construccion',

		CUMPLIMIENTO:
			'Evidencia ficticia de cumplimiento',

		PAGO_SIMULADO:
			'Comprobante ficticio de pago simulado'
	]

	codigosBase.each { codigo ->

		File archivo = crearPdf(
			descripciones[codigo]
		)

		def carga = S.cargarPdf(
			agente,
			naveId,
			requisitos[codigo].id,
			archivo
		)

		WS.verifyResponseStatusCode(carga, 200)

		archivos[codigo] = archivo

		KeywordUtil.logInfo(
			"S10_06_06 | ${codigo} cargado " +
			"| SHA256=${S.sha256(archivo)}"
		)
	}

	KeywordUtil.logInfo(
		'S10_06_06 APROBADO | Cuatro PDF base cargados.'
	)

	aprobados++

	// =================================================
	// ESCENARIO 07 - Cargar certificado tecnico.
	// =================================================

	File pdfTecnico = crearPdf(
		'Certificado ficticio de seguridad'
	)

	def cargaTecnica = S.cargarPdf(
		agente,
		naveId,
		tecnico.id,
		pdfTecnico
	)

	WS.verifyResponseStatusCode(cargaTecnica, 200)

	archivos[tecnico.codigo] = pdfTecnico

	KeywordUtil.logInfo(
		'S10_06_07 APROBADO | ' +
		'Certificado tecnico ficticio cargado.'
	)

	aprobados++

	// =================================================
	// ESCENARIO 08 - Integridad de evidencias.
	// =================================================

	def archivosCargados = S.detalle(
		agente,
		naveId
	)

	assert archivosCargados.requisitos.size() == 5

	archivosCargados.requisitos.each { requisito ->

		File original = archivos[requisito.codigo]

		assert original != null :
			"No se encontro archivo local para ${requisito.codigo}"

		assert requisito.evidenciaId != null :
			"No se guardo evidencia para ${requisito.codigo}"

		String hashLocal = S.sha256(original)

		assert requisito.hashSha256.equalsIgnoreCase(hashLocal) :
			"Hash almacenado incorrecto para ${requisito.codigo}"

		def descarga = descargarBytes(
			dgmm,
			naveId,
			requisito.evidenciaId
		)

		byte[] bytesLocales = Files.readAllBytes(
			original.toPath()
		)

		assert java.util.Arrays.equals(
			bytesLocales,
			descarga.bytes
		) :
			"La evidencia ${requisito.codigo} " +
			"cambio durante la descarga."

		assert descarga.hash.equalsIgnoreCase(hashLocal)

		KeywordUtil.logInfo(
			"S10_06_08 | ${requisito.codigo} | " +
			"Evidencia=${requisito.evidenciaId} | SHA256 OK"
		)
	}

	KeywordUtil.logInfo(
		'S10_06_08 APROBADO | ' +
		'Cinco evidencias verificadas byte a byte.'
	)

	aprobados++

	// =================================================
	// ESCENARIO 09 - Enviar a revision.
	// =================================================

	def envio = S.enviar(
		agente,
		naveId
	)

	WS.verifyResponseStatusCode(envio, 200)

	def enviado = H.json(envio)

	assert enviado.solicitud.estado == 'EN_REVISION'

	assert enviado.solicitud.ultimoEnvioId != null

	assert enviado.envios.size() == 1

	assert enviado.envios[0].evidencias.size() == 5

	def envioId = enviado.solicitud.ultimoEnvioId

	// Comprobar que el historial registra el envio.
	assert enviado.historial.any {
		it.accion == 'ENVIAR'
	}

	KeywordUtil.logInfo(
		"S10_06_09 APROBADO | Nave=${naveId} " +
		"| Envio=${envioId} | Estado=EN_REVISION"
	)

	aprobados++

	// =================================================
	// RESULTADO GENERAL.
	// =================================================

	assert aprobados == 9 :
		"Se aprobaron ${aprobados} de nueve escenarios."

	KeywordUtil.markPassed(
		"S10_06 aprobado: ${aprobados}/9 escenarios. " +
		"Nave=${naveId}, envio=${envioId}. " +
		"Se validaron carga, formatos, limite de tamaño, " +
		"integridad SHA-256 y primer envio a revision."
	)

} finally {

	// Eliminar archivos locales temporales.
	temporales.each { archivo ->

		if (archivo != null && archivo.exists()) {
			archivo.delete()
		}
	}
}
