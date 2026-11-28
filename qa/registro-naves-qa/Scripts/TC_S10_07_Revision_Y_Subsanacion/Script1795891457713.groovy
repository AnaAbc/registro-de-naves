import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

// =====================================================
// S10_07 - REVISION Y SUBSANACION DE EVIDENCIAS
// =====================================================

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')

assert agente != null
assert dgmm != null

int aprobados = 0
List<File> temporales = []

def crearPdf = { String descripcion ->
	File archivo = S.generarPdf(descripcion)
	temporales.add(archivo)
	return archivo
}

try {

	// =================================================
	// 01 - PREPARAR NAVE Y PRIMER ENVIO
	// =================================================

	def naveId = S.prepararNaveAprobada(agente, dgmm)

	def crear = S.crear(
		agente, naveId, 'CONSTRUCCION'
	)

	WS.verifyResponseStatusCode(crear, 201)

	def requisitoTecnico = S.agregarRequisito(
		dgmm, naveId,
		'Certificado tecnico ficticio S10',
		'TECNICO',
		'Requisito academico para probar subsanacion'
	)

	WS.verifyResponseStatusCode(requisitoTecnico, 200)

	def confirmar = S.confirmar(
		dgmm, naveId, false,
		'Catalogo confirmado para pruebas de subsanacion.'
	)

	WS.verifyResponseStatusCode(confirmar, 200)

	def detalle = S.detalle(agente, naveId)

	assert detalle.requisitos.size() == 5

	// Guardar los ID de requisitos y los archivos.
	Map<String, File> archivos = [:]

	detalle.requisitos.each { requisito ->

		File archivo = crearPdf(
			"Evidencia ficticia inicial - ${requisito.codigo}"
		)

		def carga = S.cargarPdf(
			agente, naveId, requisito.id, archivo
		)

		WS.verifyResponseStatusCode(carga, 200)

		archivos[requisito.codigo] = archivo
	}

	def envioInicial = S.enviar(agente, naveId)

	WS.verifyResponseStatusCode(envioInicial, 200)

	def primerDetalle = H.json(envioInicial)

	assert primerDetalle.solicitud.estado == 'EN_REVISION'
	assert primerDetalle.envios.size() == 1

	def envioId1 = primerDetalle.solicitud.ultimoEnvioId

	def evidencias1 = primerDetalle.envios[0].evidencias

	assert evidencias1.size() == 5

	KeywordUtil.logInfo(
		"S10_07_01 APROBADO | Nave=${naveId} " +
		"| Primer envio=${envioId1}"
	)

	aprobados++

	// =================================================
	// 02 - APROBAR CUATRO Y OBSERVAR UNA
	// =================================================

	String codigoObservado = 'CUMPLIMIENTO'

	Map requisitosPorCodigo = S.detalle(
		dgmm, naveId
	).requisitos.collectEntries {
		[(it.codigo): it]
	}

	def requisitoObservado =
		requisitosPorCodigo[codigoObservado]

	assert requisitoObservado != null

	def evidenciaObservadaId =
		requisitoObservado.evidenciaId

	int cantidadAprobadas = 0
	int cantidadObservadas = 0

	evidencias1.each { evidencia ->

		boolean observar =
			evidencia.requisitoId == requisitoObservado.id

		String decision =
			observar ? 'OBSERVAR' : 'APROBAR'

		String observacion = observar ?
			'El documento ficticio debe corregirse y reenviarse.' :
			'Documento ficticio revisado y aprobado.'

		def respuesta = S.revisar(
			dgmm,
			naveId,
			evidencia.evidenciaId,
			envioId1,
			decision,
			observacion
		)

		WS.verifyResponseStatusCode(respuesta, 200)

		if (observar) {
			cantidadObservadas++
		} else {
			cantidadAprobadas++
		}
	}

	assert cantidadAprobadas == 4
	assert cantidadObservadas == 1

	def revisado = S.detalle(dgmm, naveId)

	def primerEnvioRevisado = revisado.envios.find {
		it.id == envioId1
	}

	assert primerEnvioRevisado != null

	assert primerEnvioRevisado.evidencias.count {
		it.decision == 'APROBADA'
	} == 4

	assert primerEnvioRevisado.evidencias.count {
		it.decision == 'OBSERVADA'
	} == 1

	KeywordUtil.logInfo(
		'S10_07_02 APROBADO | 4 aprobadas y 1 observada.'
	)

	aprobados++

	// =================================================
	// 03 - NO APROBAR CON OBSERVACIONES
	// =================================================

	def aprobacionPrematura = S.aprobar(
		dgmm, naveId, envioId1
	)

	WS.verifyResponseStatusCode(
		aprobacionPrematura, 409
	)

	assert S.detalle(dgmm, naveId)
		.solicitud.estado == 'EN_REVISION'

	KeywordUtil.logInfo(
		'S10_07_03 APROBADO | ' +
		'Emision bloqueada por evidencia observada.'
	)

	aprobados++

	// =================================================
	// 04 - DEVOLVER PARA SUBSANACION
	// =================================================

	def devolucion = S.devolver(
		dgmm,
		naveId,
		envioId1,
		'Corregir la evidencia de cumplimiento.'
	)

	WS.verifyResponseStatusCode(devolucion, 200)

	def devuelto = H.json(devolucion)

	assert devuelto.solicitud.estado == 'SUBSANACION'
	assert devuelto.solicitud.ultimoEnvioId == envioId1

	assert devuelto.historial.any {
		it.accion == 'DEVOLVER' &&
		it.estadoNuevo == 'SUBSANACION'
	}

	KeywordUtil.logInfo(
		'S10_07_04 APROBADO | Estado=SUBSANACION.'
	)

	aprobados++

	// =================================================
	// 05 - IMPEDIR CAMBIAR EVIDENCIA APROBADA
	// =================================================

	def requisitoAprobado = devuelto.requisitos.find {
		it.codigo == 'DESIGNACION_RESIDENTE'
	}

	assert requisitoAprobado != null

	def evidenciaAprobadaAnterior =
		requisitoAprobado.evidenciaId

	File intentoCambio = crearPdf(
		'Intento de modificar evidencia ya aprobada'
	)

	def cambioNoPermitido = S.cargarPdf(
		agente,
		naveId,
		requisitoAprobado.id,
		intentoCambio
	)

	WS.verifyResponseStatusCode(
		cambioNoPermitido, 409
	)

	def despuesCambio = S.detalle(
		agente, naveId
	)

	assert despuesCambio.requisitos.find {
		it.id == requisitoAprobado.id
	}.evidenciaId == evidenciaAprobadaAnterior

	KeywordUtil.logInfo(
		'S10_07_05 APROBADO | ' +
		'Evidencia aprobada protegida contra cambios.'
	)

	aprobados++

	// =================================================
	// 06 - REENVIAR SIN CORREGIR NO ESTA PERMITIDO
	// =================================================

	def reenvioSinCambios = S.enviar(
		agente, naveId
	)

	WS.verifyResponseStatusCode(
		reenvioSinCambios, 409
	)

	def sinCambios = S.detalle(agente, naveId)

	assert sinCambios.solicitud.estado == 'SUBSANACION'
	assert sinCambios.envios.size() == 1

	KeywordUtil.logInfo(
		'S10_07_06 APROBADO | ' +
		'Reenvio rechazado sin nueva version.'
	)

	aprobados++

	// =================================================
	// 07 - SUBIR VERSION CORREGIDA
	// =================================================

	File archivoCorregido = crearPdf(
		'Evidencia ficticia corregida - cumplimiento V2'
	)

	def cargaCorregida = S.cargarPdf(
		agente,
		naveId,
		requisitoObservado.id,
		archivoCorregido
	)

	WS.verifyResponseStatusCode(cargaCorregida, 200)

	def corregido = S.detalle(
		agente, naveId
	)

	def requisitoCorregido = corregido.requisitos.find {
		it.id == requisitoObservado.id
	}

	assert requisitoCorregido.evidenciaId !=
		   evidenciaObservadaId :
		'La correccion reutilizo el ID anterior.'

	assert requisitoCorregido.version == 2 :
		'La evidencia corregida no es version 2.'

	assert requisitoCorregido.hashSha256 ==
		   S.sha256(archivoCorregido)

	def evidenciaCorregidaId =
		requisitoCorregido.evidenciaId

	// El primer envio debe conservar su archivo
	// original y la decision OBSERVADA.
	def historico1 = corregido.envios.find {
		it.id == envioId1
	}

	def evidenciaHistorica = historico1.evidencias.find {
		it.requisitoId == requisitoObservado.id
	}

	assert evidenciaHistorica.evidenciaId ==
		   evidenciaObservadaId

	assert evidenciaHistorica.decision == 'OBSERVADA'

	KeywordUtil.logInfo(
		"S10_07_07 APROBADO | " +
		"Anterior=${evidenciaObservadaId}, " +
		"corregida=${evidenciaCorregidaId}"
	)

	aprobados++

	// =================================================
	// 08 - SEGUNDO ENVIO CON REVISION INDEPENDIENTE
	// =================================================

	def reenvio = S.enviar(
		agente, naveId
	)

	WS.verifyResponseStatusCode(reenvio, 200)

	def segundoDetalle = H.json(reenvio)

	assert segundoDetalle.solicitud.estado == 'EN_REVISION'
	assert segundoDetalle.envios.size() == 2

	def envioId2 =
		segundoDetalle.solicitud.ultimoEnvioId

	assert envioId2 != envioId1

	def segundoEnvio = segundoDetalle.envios.find {
		it.id == envioId2
	}

	assert segundoEnvio.numero == 2
	assert segundoEnvio.evidencias.size() == 5

	// Debe incluir la version corregida.
	assert segundoEnvio.evidencias.any {
		it.evidenciaId == evidenciaCorregidaId
	}

	// Ninguna decision del envio 1 se hereda.
	assert segundoEnvio.evidencias.every {
		it.decision == null
	} :
		'El segundo envio heredo decisiones anteriores.'

	// Los cuatro archivos no observados mantienen
	// exactamente los mismos ID.
	def primerEnvioFinal = segundoDetalle.envios.find {
		it.id == envioId1
	}

	primerEnvioFinal.evidencias.findAll {
		it.requisitoId != requisitoObservado.id
	}.each { anterior ->

		def actual = segundoEnvio.evidencias.find {
			it.requisitoId == anterior.requisitoId
		}

		assert actual != null
		assert actual.evidenciaId == anterior.evidenciaId
		assert actual.hashSha256 == anterior.hashSha256
	}

	KeywordUtil.logInfo(
		"S10_07_08 APROBADO | " +
		"Envio1=${envioId1}, envio2=${envioId2}. " +
		'Revision independiente.'
	)

	aprobados++

	// =================================================
	// 09 - DECISION CON ENVIO OBSOLETO
	// =================================================

	def decisionObsoleta = S.revisar(
		dgmm,
		naveId,
		evidenciaCorregidaId,
		envioId1,
		'APROBAR',
		'Intento de revision desde pantalla antigua'
	)

	WS.verifyResponseStatusCode(
		decisionObsoleta, 409
	)

	def estadoFinal = S.detalle(
		dgmm, naveId
	)

	assert estadoFinal.solicitud.estado == 'EN_REVISION'
	assert estadoFinal.solicitud.ultimoEnvioId == envioId2

	def envioActual = estadoFinal.envios.find {
		it.id == envioId2
	}

	assert envioActual.evidencias.every {
		it.decision == null
	}

	assert estadoFinal.historial.count {
		it.accion == 'ENVIAR'
	} == 2

	assert estadoFinal.historial.any {
		it.accion == 'CARGAR_ARCHIVO' &&
		it.evidenciaId == evidenciaCorregidaId
	}

	KeywordUtil.logInfo(
		'S10_07_09 APROBADO | ' +
		'Decision obsoleta rechazada HTTP 409.'
	)

	aprobados++

	// =================================================
	// RESULTADO GENERAL
	// =================================================

	assert aprobados == 9

	KeywordUtil.markPassed(
		"S10_07 aprobado: ${aprobados}/9 escenarios. " +
		"Nave=${naveId}. " +
		"Primer envio=${envioId1}. " +
		"Segundo envio=${envioId2}. " +
		'Se verificaron revisiones, devolucion, ' +
		'subsanacion, versionado, inmutabilidad ' +
		'y proteccion contra decisiones obsoletas.'
	)

} finally {

	temporales.each { archivo ->
		if (archivo != null && archivo.exists()) {
			archivo.delete()
		}
	}
}

