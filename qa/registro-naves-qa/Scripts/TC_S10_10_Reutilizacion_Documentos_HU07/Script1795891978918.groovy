import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

import java.nio.file.Files
import java.security.MessageDigest
import java.util.Arrays

// =====================================================
// S10_10 - REUTILIZACION DE DOCUMENTOS HU-07
// 10 escenarios agrupados.
// =====================================================

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')

assert agente != null
assert dgmm != null

int aprobados = 0
List<File> temporales = []

def verificar = { String escenario, def respuesta,
				  int esperado ->

	assert respuesta.getStatusCode() == esperado :
		"${escenario}: esperado HTTP ${esperado}, " +
		"obtenido ${respuesta.getStatusCode()}. " +
		respuesta.getResponseBodyContent()

	KeywordUtil.logInfo(
		"${escenario} APROBADO | HTTP ${esperado}"
	)

	aprobados++
}

def hashBytes = { byte[] bytes ->
	MessageDigest.getInstance('SHA-256')
		.digest(bytes)
		.encodeHex()
		.toString()
}

// Descargar una respuesta binaria y verificar su hash.
def obtenerPdf = { def respuesta ->

	WS.verifyResponseStatusCode(respuesta, 200)

	File archivo = File.createTempFile(
		's10-reutilizacion-', '.pdf'
	)

	temporales.add(archivo)

	respuesta.writeResponseBodyToFile(
		archivo.absolutePath
	)

	byte[] bytes = Files.readAllBytes(
		archivo.toPath()
	)

	assert bytes.length >= 5

	assert new String(
		bytes, 0, 5, 'US-ASCII'
	) == '%PDF-'

	return [
		bytes: bytes,
		hash: hashBytes(bytes)
	]
}

try {

	// =================================================
	// 01 - NAVE APROBADA Y CREACION DE PATENTE.
	// =================================================
	
	def naveId = S.prepararNaveAprobada(
		agente, dgmm
	)
	
	def inicial = S.detalle(agente, naveId)
	
	assert inicial.habilitada == true
	assert inicial.solicitud == null
	
	// Primero debemos crear el borrador.
	def creacion = S.crear(
		agente, naveId, 'CONSTRUCCION'
	)
	
	WS.verifyResponseStatusCode(creacion, 201)
	
	def borrador = H.json(creacion)
	
	assert borrador.solicitud != null
	assert borrador.solicitud.estado == 'BORRADOR'
	
	// Ahora la respuesta incluye documentosReutilizables.
	def fuentes = borrador.documentosReutilizables
	
	assert fuentes instanceof List :
		'No se obtuvo el listado de documentos HU-07.'
	
	def propiedad = fuentes.find {
		it.tipo == 'CERTIFICADO_PROPIEDAD' &&
		it.estado == 'APROBADO'
	}
	
	assert propiedad != null :
		'No se encontro certificado de propiedad aprobado.'
	
	assert propiedad.id != null
	assert propiedad.version != null
	assert propiedad.hashSha256 != null
	
	def documentoId = propiedad.id
	def documentoVersion = propiedad.version
	
	KeywordUtil.logInfo(
		"S10_10_01 APROBADO | Nave=${naveId} " +
		"| Documento=${documentoId} " +
		"| Version=${documentoVersion}"
	)
	
	aprobados++

	// =================================================
	// 02 - CREAR PATENTE Y REQUISITO TECNICO.
	// =================================================

	def requisitoNuevo = S.agregarRequisito(
		dgmm,
		naveId,
		'Certificado tecnico reutilizable QA',
		'TECNICO',
		'Requisito ficticio para comprobar HU-07'
	)

	WS.verifyResponseStatusCode(requisitoNuevo, 200)

	def detalle = S.detalle(dgmm, naveId)

	def tecnico = detalle.requisitos.find {
		it.nombre == 'Certificado tecnico reutilizable QA'
	}

	assert tecnico != null
	assert tecnico.clase == 'TECNICO'
	assert tecnico.tipoOrigen == null
	assert tecnico.evidenciaId == null

	def requisitoId = tecnico.id

	KeywordUtil.logInfo(
		"S10_10_02 APROBADO | " +
		"Requisito tecnico=${requisitoId}"
	)

	aprobados++

	// =================================================
	// 03 - REFERENCIAR SIN AUTORIZACION.
	// =================================================

	def sinAutorizacion = S.referenciar(
		agente,
		naveId,
		requisitoId,
		documentoId
	)

	verificar('S10_10_03', sinAutorizacion, 409)

	assert S.detalle(agente, naveId)
		.requisitos.find {
			it.id == requisitoId
		}.evidenciaId == null

	// =================================================
	// 04 - EL AGENTE NO AUTORIZA REUTILIZACION.
	// =================================================

	def intentoAgente = S.autorizarReutilizacion(
		agente,
		naveId,
		requisitoId,
		'CERTIFICADO_PROPIEDAD',
		'Intento de autorizacion por agente'
	)

	verificar('S10_10_04', intentoAgente, 403)

	// =================================================
	// 05 - DGMM AUTORIZA EL TIPO.
	// =================================================

	def autorizacion = S.autorizarReutilizacion(
		dgmm,
		naveId,
		requisitoId,
		'CERTIFICADO_PROPIEDAD',
		'Se autoriza expresamente la reutilizacion ' +
		'del certificado de propiedad para este ' +
		'requisito ficticio.'
	)

	WS.verifyResponseStatusCode(autorizacion, 200)

	def autorizado = S.detalle(dgmm, naveId)

	def reqAutorizado = autorizado.requisitos.find {
		it.id == requisitoId
	}

	assert reqAutorizado.tipoOrigen ==
		'CERTIFICADO_PROPIEDAD'

	assert autorizado.solicitud.requisitosConfirmados == false

	assert autorizado.historial.any {
		it.accion == 'PERMITIR_REUTILIZACION' &&
		it.requisitoId == requisitoId
	}

	KeywordUtil.logInfo(
		'S10_10_05 APROBADO | ' +
		'DGMM autorizo tipo CERTIFICADO_PROPIEDAD.'
	)

	aprobados++

	// =================================================
	// 06 - TIPO INCOMPATIBLE.
	// =================================================

	def poder = fuentes.find {
		it.tipo == 'PODER_NOTARIAL'
	}

	assert poder != null

	def tipoIncompatible = S.referenciar(
		agente,
		naveId,
		requisitoId,
		poder.id
	)

	verificar('S10_10_06', tipoIncompatible, 409)

	// =================================================
	// 07 - DOCUMENTO DE OTRA NAVE.
	// =================================================

	// Crear una segunda nave para comprobar el
	// aislamiento entre expedientes.
	def otraNaveId = S.prepararNaveAprobada(
		agente, dgmm
	)
	
	// Crear borrador para que la respuesta incluya
	// documentosReutilizables.
	def otraCreacion = S.crear(
		agente,
		otraNaveId,
		'CONSTRUCCION'
	)
	
	WS.verifyResponseStatusCode(otraCreacion, 201)
	
	def otroDetalle = S.detalle(
		agente, otraNaveId
	)
	
	assert otroDetalle.documentosReutilizables instanceof List

	def documentoAjeno = otroDetalle
		.documentosReutilizables.find {
			it.tipo == 'CERTIFICADO_PROPIEDAD'
		}

	assert documentoAjeno != null

	def otraNave = S.referenciar(
		agente,
		naveId,
		requisitoId,
		documentoAjeno.id
	)

	verificar('S10_10_07', otraNave, 404)

	// =================================================
	// 08 - REFERENCIAR VERSION EXACTA.
	// =================================================

	def referencia = S.referenciar(
		agente,
		naveId,
		requisitoId,
		documentoId
	)

	WS.verifyResponseStatusCode(referencia, 200)

	def referenciado = S.detalle(
		agente, naveId
	)

	def reqReferenciado = referenciado.requisitos.find {
		it.id == requisitoId
	}

	assert reqReferenciado.evidenciaId != null

	assert reqReferenciado.origenDocumentoId ==
		documentoId

	assert reqReferenciado.version == 1

	assert reqReferenciado.hashSha256
		.equalsIgnoreCase(propiedad.hashSha256)

	def evidenciaId = reqReferenciado.evidenciaId

	KeywordUtil.logInfo(
		"S10_10_08 APROBADO | Documento HU07=${documentoId} " +
		"| Evidencia patente=${evidenciaId}"
	)

	aprobados++

	// =================================================
	// 09 - VERIFICAR BYTES Y REVISION INDEPENDIENTE.
	// =================================================

	def fuenteDescargada = obtenerPdf(
		H.pedir(
			agente,
			"/api/naves/${naveId}/documentos/" +
			"${documentoId}/archivo"
		)
	)

	def evidenciaDescargada = obtenerPdf(
		S.descargarEvidencia(
			agente,
			naveId,
			evidenciaId
		)
	)

	assert Arrays.equals(
		fuenteDescargada.bytes,
		evidenciaDescargada.bytes
	) :
		'La evidencia referenciada no conserva los bytes.'

	assert fuenteDescargada.hash ==
		evidenciaDescargada.hash

	assert evidenciaDescargada.hash.equalsIgnoreCase(
		propiedad.hashSha256
	)

	// La aprobacion HU-07 no se hereda.
	def finalReferencia = S.detalle(
		agente, naveId
	).requisitos.find {
		it.id == requisitoId
	}

	assert finalReferencia.decision == null :
		'La evidencia heredo una decision de revision.'

	assert finalReferencia.origenDocumentoId ==
		documentoId

	KeywordUtil.logInfo(
		"S10_10_09 APROBADO | SHA256=" +
		"${evidenciaDescargada.hash} | " +
		"Sin revision heredada."
	)

	aprobados++

	// =================================================
	// 10 - CONFIRMAR CATALOGO Y BLOQUEAR ENVIO
	//      INCOMPLETO.
	// =================================================

	def confirmacion = S.confirmar(
		dgmm,
		naveId,
		false,
		'Se confirma requisito tecnico con ' +
		'reutilizacion autorizada de HU-07.'
	)

	WS.verifyResponseStatusCode(confirmacion, 200)

	def confirmado = S.detalle(
		agente, naveId
	)

	assert confirmado.solicitud.requisitosConfirmados == true

	assert confirmado.requisitos.find {
		it.id == requisitoId
	}.evidenciaId == evidenciaId

	// La reutilizacion no reemplaza los otros
	// cuatro documentos base de la patente.
	def envioIncompleto = S.enviar(
		agente, naveId
	)

	WS.verifyResponseStatusCode(envioIncompleto, 409)

	def posterior = S.detalle(
		agente, naveId
	)

	assert posterior.solicitud.estado == 'BORRADOR'
	assert posterior.envios.isEmpty()
	assert posterior.requisitos.size() == 5

	KeywordUtil.logInfo(
		'S10_10_10 APROBADO | ' +
		'Reutilizacion conservada, envio incompleto ' +
		'rechazado y borrador intacto.'
	)

	aprobados++

	// =================================================
	// RESULTADO GENERAL.
	// =================================================

	assert aprobados == 10

	KeywordUtil.markPassed(
		"S10_10 aprobado: ${aprobados}/10 escenarios. " +
		"Nave=${naveId}, documento HU07=${documentoId}, " +
		"version=${documentoVersion}, " +
		"evidencia patente=${evidenciaId}. " +
		"Se verificaron autorizacion DGMM, " +
		"pertenencia, tipo, bytes, SHA-256 " +
		"y revision independiente."
	)

} finally {

	temporales.each { archivo ->
		if (archivo != null && archivo.exists()) {
			archivo.delete()
		}
	}
}