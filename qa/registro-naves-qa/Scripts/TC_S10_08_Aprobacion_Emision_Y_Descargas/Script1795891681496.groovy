import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

import java.nio.file.Files
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.ZonedDateTime
import java.time.ZoneId

// =====================================================
// S10_08 - APROBACION, EMISION Y DESCARGAS
// 9 escenarios agrupados.
// =====================================================

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')
String auditor = H.login('auditor@navesitas.pa')

assert agente != null
assert dgmm != null
assert auditor != null

int aprobados = 0
List<File> temporales = []

def crearPdf = { String descripcion ->

	File archivo = S.generarPdf(descripcion)
	temporales.add(archivo)
	return archivo
}

// Calcular SHA-256 de un arreglo de bytes.
def calcularHash = { byte[] bytes ->

	MessageDigest.getInstance('SHA-256')
		.digest(bytes)
		.encodeHex()
		.toString()
}

// Descargar el PDF conservando sus bytes binarios.
def descargar = { String cookie, def naveId ->

	def respuesta = S.descargarPatente(cookie, naveId)

	WS.verifyResponseStatusCode(respuesta, 200)

	String contenidoTipo = respuesta.getContentType()

	assert contenidoTipo?.toLowerCase()
		?.contains('application/pdf') :
		"Content-Type inesperado: ${contenidoTipo}"

	File archivo = File.createTempFile(
		's10-patente-descarga-', '.pdf'
	)

	temporales.add(archivo)

	respuesta.writeResponseBodyToFile(
		archivo.absolutePath
	)

	byte[] bytes = Files.readAllBytes(
		archivo.toPath()
	)

	assert bytes.length > 100

	assert new String(
		bytes, 0, 5, StandardCharsets.US_ASCII
	) == '%PDF-'

	String hash = calcularHash(bytes)

	String hashServidor = respuesta.getHeaderField(
		'X-Content-SHA256'
	)

	assert hashServidor != null
	assert hashServidor.equalsIgnoreCase(hash) :
		'El hash recibido no coincide con el contenido.'

	String disposicion = respuesta.getHeaderField(
		'Content-Disposition'
	)

	assert disposicion?.toLowerCase()
		?.contains('attachment') :
		'La descarga no indica attachment.'

	return [
		bytes: bytes,
		hash: hash,
		respuesta: respuesta
	]
}

try {

	// =================================================
	// 01 - CREAR NAVE Y BORRADOR.
	// =================================================

	def naveId = S.prepararNaveAprobada(
		agente, dgmm
	)

	def creacion = S.crear(
		agente, naveId, 'CONSTRUCCION'
	)

	WS.verifyResponseStatusCode(creacion, 201)

	def borrador = H.json(creacion)

	assert borrador.solicitud.estado == 'BORRADOR'
	assert borrador.requisitos.size() == 4

	def solicitudId = borrador.solicitud.id

	KeywordUtil.logInfo(
		"S10_08_01 APROBADO | Nave=${naveId} " +
		"| Solicitud=${solicitudId}"
	)

	aprobados++

	// =================================================
	// 02 - CARGAR EVIDENCIAS Y ENVIAR.
	// =================================================

	def requisitoTecnico = S.agregarRequisito(
		dgmm,
		naveId,
		'Certificado ficticio de seguridad para emision',
		'TECNICO',
		'Validacion integral de patente provisional'
	)

	WS.verifyResponseStatusCode(
		requisitoTecnico, 200
	)

	def confirmacion = S.confirmar(
		dgmm,
		naveId,
		false,
		'Catalogo confirmado para emision academica.'
	)

	WS.verifyResponseStatusCode(
		confirmacion, 200
	)

	def configurado = S.detalle(agente, naveId)

	assert configurado.requisitos.size() == 5
	assert configurado.solicitud.requisitosConfirmados

	configurado.requisitos.each { requisito ->

		File archivo = crearPdf(
			"Evidencia ficticia de emision - ${requisito.codigo}"
		)

		def carga = S.cargarPdf(
			agente,
			naveId,
			requisito.id,
			archivo
		)

		WS.verifyResponseStatusCode(carga, 200)
	}

	def envio = S.enviar(agente, naveId)

	WS.verifyResponseStatusCode(envio, 200)

	def enviado = H.json(envio)

	assert enviado.solicitud.estado == 'EN_REVISION'
	assert enviado.envios.size() == 1

	def envioId = enviado.solicitud.ultimoEnvioId

	def evidencias = enviado.envios[0].evidencias

	assert evidencias.size() == 5
	assert evidencias.every { it.evidenciaId != null }

	KeywordUtil.logInfo(
		"S10_08_02 APROBADO | Envio=${envioId} " +
		'| Cinco PDF enviados.'
	)

	aprobados++

	// =================================================
	// 03 - IMPEDIR APROBACION PREMATURA.
	// =================================================

	def prematura = S.aprobar(
		dgmm, naveId, envioId
	)

	WS.verifyResponseStatusCode(prematura, 409)

	def sinAprobar = S.detalle(dgmm, naveId)

	assert sinAprobar.solicitud.estado == 'EN_REVISION'
	assert sinAprobar.emision == null

	KeywordUtil.logInfo(
		'S10_08_03 APROBADO | ' +
		'Emision rechazada sin revisar evidencias.'
	)

	aprobados++

	// =================================================
	// 04 - APROBAR LAS CINCO EVIDENCIAS.
	// =================================================

	int documentosAprobados = 0

	evidencias.each { evidencia ->

		def revision = S.revisar(
			dgmm,
			naveId,
			evidencia.evidenciaId,
			envioId,
			'APROBAR',
			'Evidencia ficticia verificada para emision'
		)

		WS.verifyResponseStatusCode(revision, 200)

		documentosAprobados++
	}

	assert documentosAprobados == 5

	def revisado = S.detalle(dgmm, naveId)

	def envioRevisado = revisado.envios.find {
		it.id == envioId
	}

	assert envioRevisado != null

	assert envioRevisado.evidencias.every {
		it.decision == 'APROBADA'
	}

	KeywordUtil.logInfo(
		'S10_08_04 APROBADO | ' +
		'Cinco evidencias aprobadas por DGMM.'
	)

	aprobados++

	// =================================================
	// 05 - APROBAR Y EMITIR PATENTE.
	// =================================================

	def aprobacion = S.aprobar(
		dgmm, naveId, envioId
	)

	WS.verifyResponseStatusCode(aprobacion, 200)

	def emitido = H.json(aprobacion)

	assert emitido.solicitud.estado == 'APROBADA'
	assert emitido.emision != null

	String numero = emitido.emision.numero

	int anio = ZonedDateTime.now(
		ZoneId.of('America/Panama')
	).getYear()

	String numeroEsperado = String.format(
		'SIM-PP-%d-%06d',
		anio,
		(long) solicitudId
	)

	assert numero == numeroEsperado :
		"Numero inesperado: ${numero}"

	assert emitido.emision.datosEmitidos.contains(
		'Simulación académica de patente provisional'
	)

	assert emitido.emision.datosEmitidos.contains(
		'sin validez oficial'
	)

	assert emitido.emision.datosEmitidos.contains(
		numero
	)

	KeywordUtil.logInfo(
		"S10_08_05 APROBADO | Patente=${numero} " +
		'| Estado=APROBADA'
	)

	aprobados++

	// =================================================
	// 06 - REPETIR APROBACION SIN DUPLICAR EMISION.
	// =================================================

	def repetida = S.aprobar(
		dgmm, naveId, envioId
	)

	WS.verifyResponseStatusCode(repetida, 200)

	def despuesRepetir = H.json(repetida)

	assert despuesRepetir.solicitud.estado == 'APROBADA'
	assert despuesRepetir.emision.numero == numero

	assert despuesRepetir.historial.count {
		it.accion == 'APROBAR_EMITIR'
	} == 1 :
		'La aprobacion repetida genero otro evento.'

	KeywordUtil.logInfo(
		'S10_08_06 APROBADO | ' +
		'Aprobacion idempotente, emision unica.'
	)

	aprobados++

	// =================================================
	// 07 - DESCARGAR COMO TRES ROLES.
	// =================================================

	def pdfAgente = descargar(agente, naveId)
	def pdfDGMM = descargar(dgmm, naveId)
	def pdfAuditor = descargar(auditor, naveId)

	assert pdfAgente.bytes.length > 100
	assert pdfDGMM.bytes.length > 100
	assert pdfAuditor.bytes.length > 100

	KeywordUtil.logInfo(
		'S10_08_07 APROBADO | ' +
		'Agente, DGMM y auditor descargaron el PDF.'
	)

	aprobados++

	// =================================================
	// 08 - COMPARAR BYTES, HASH E HISTORIAL.
	// =================================================

	assert java.util.Arrays.equals(
		pdfAgente.bytes,
		pdfDGMM.bytes
	) :
		'PDF del agente y DGMM diferentes.'

	assert java.util.Arrays.equals(
		pdfAgente.bytes,
		pdfAuditor.bytes
	) :
		'PDF del agente y auditor diferentes.'

	assert pdfAgente.hash == pdfDGMM.hash
	assert pdfAgente.hash == pdfAuditor.hash

	def posteriorDescargas = S.detalle(
		agente, naveId
	)

	assert posteriorDescargas.emision.hashSha256 != null

	assert posteriorDescargas.emision.hashSha256
		.equalsIgnoreCase(pdfAgente.hash)

	assert posteriorDescargas.historial.count {
		it.accion == 'APROBAR_EMITIR'
	} == 1

	assert posteriorDescargas.envios.size() == 1

	assert posteriorDescargas.envios[0].evidencias.every {
		it.decision == 'APROBADA'
	}

	KeywordUtil.logInfo(
		"S10_08_08 APROBADO | SHA256=${pdfAgente.hash} " +
		'| Tres descargas identicas.'
	)

	aprobados++

	// =================================================
	// 09 - CONSERVAR REGISTRO Y EVITAR DUPLICADOS.
	// =================================================

	def tramite = H.json(
		H.pedir(
			dgmm,
			"/api/naves/${naveId}/tramite"
		)
	)

	assert tramite.estado == 'APROBADA' :
		'Se altero el tramite original.'

	def patenteFinal = S.detalle(
		agente, naveId
	)

	assert patenteFinal.habilitada == true :
		'La nave dejo de estar habilitada.'

	assert patenteFinal.solicitud.estado == 'APROBADA'
	assert patenteFinal.emision.numero == numero

	// La nave sigue cumpliendo la regla de estar
	// REGISTRADA, comprobada por habilitada=true.
	def duplicado = S.crear(
		agente, naveId, 'CONSTRUCCION'
	)

	WS.verifyResponseStatusCode(duplicado, 409)

	def ultimoDetalle = S.detalle(
		agente, naveId
	)

	assert ultimoDetalle.solicitud.id == solicitudId
	assert ultimoDetalle.emision.numero == numero

	KeywordUtil.logInfo(
		'S10_08_09 APROBADO | ' +
		'Registro conservado y solicitud duplicada rechazada.'
	)

	aprobados++

	// =================================================
	// RESULTADO GENERAL.
	// =================================================

	assert aprobados == 9

	KeywordUtil.markPassed(
		"S10_08 aprobado: ${aprobados}/9 escenarios. " +
		"Nave=${naveId}, patente=${numero}. " +
		"Se verificaron aprobacion, emision unica, " +
		"PDF identico para tres roles, integridad " +
		"SHA-256, historial y proteccion de duplicados."
	)

} finally {

	temporales.each { archivo ->

		if (archivo != null && archivo.exists()) {
			archivo.delete()
		}
	}
}
