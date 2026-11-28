import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

// =====================================================
// S10_11 - VALIDACIONES Y PROTECCION DE ESTADOS
// 11 escenarios agrupados.
// =====================================================

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')
String auditor = H.login('auditor@navesitas.pa')

assert agente != null
assert dgmm != null
assert auditor != null

int aprobados = 0
List<File> temporales = []

def verificar = { String nombre, def respuesta, int estado ->

	assert respuesta.getStatusCode() == estado :
		"${nombre}: esperado ${estado}, obtenido " +
		"${respuesta.getStatusCode()}. " +
		"${respuesta.getResponseBodyContent()}"

	KeywordUtil.logInfo(
		"${nombre} | HTTP ${estado}"
	)
}

try {

	// =================================================
	// 01 - CREAR EXPEDIENTE.
	// =================================================

	def naveId = S.prepararNaveAprobada(
		agente, dgmm
	)

	def crear = S.crear(
		agente, naveId, 'CONSTRUCCION'
	)

	verificar('S10_11_01', crear, 201)

	def borrador = H.json(crear)

	assert borrador.solicitud.estado == 'BORRADOR'
	assert borrador.requisitos.size() == 4

	def solicitudId = borrador.solicitud.id

	aprobados++

	// =================================================
	// 02 - LISTADOS POR ROL.
	// =================================================

	[agente, dgmm, auditor].each { cookie ->

		def respuesta = S.listar(cookie)

		assert respuesta.getStatusCode() == 200

		def lista = H.json(respuesta)

		assert lista instanceof List

		assert lista.any {
			it.naveId == naveId &&
			it.estado == 'BORRADOR'
		}
	}

	KeywordUtil.logInfo(
		'S10_11_02 APROBADO | Listados de tres roles.'
	)

	aprobados++

	// =================================================
	// 03 - FILTRO BORRADOR.
	// =================================================

	def filtroBorrador = S.listar(
		agente, 'BORRADOR'
	)

	verificar('S10_11_03', filtroBorrador, 200)

	def borradores = H.json(filtroBorrador)

	assert borradores.any {
		it.naveId == naveId
	}

	assert borradores.every {
		it.estado == 'BORRADOR'
	}

	aprobados++

	// =================================================
	// 04 - FILTRO INVALIDO.
	// =================================================

	verificar(
		'S10_11_04',
		S.listar(agente, 'ESTADO_INVENTADO'),
		400
	)

	aprobados++

	// =================================================
	// 05 - PROCEDENCIA INVALIDA.
	// =================================================

	verificar(
		'S10_11_05',
		S.crear(
			agente, naveId, 'PROCEDENCIA_INVENTADA'
		),
		400
	)

	assert S.detalle(agente, naveId)
		.solicitud.id == solicitudId

	aprobados++

	// =================================================
	// 06 - DECLARACION TECNICA INCORRECTA.
	// =================================================

	// No hay requisitos TECNICO.
	// Por eso sinTecnicosAdicionales=false contradice
	// el catalogo actual.

	verificar(
		'S10_11_06',
		S.confirmar(
			dgmm,
			naveId,
			false,
			'Declaracion incorrecta de prueba'
		),
		409
	)

	assert S.detalle(dgmm, naveId)
		.solicitud.requisitosConfirmados == false

	aprobados++

	// =================================================
	// 07 - DECLARAR AUSENCIA DE TECNICOS.
	// =================================================

	def confirmar = S.confirmar(
		dgmm,
		naveId,
		true,
		'En este caso academico no se requieren ' +
		'certificados tecnicos adicionales.'
	)

	verificar('S10_11_07', confirmar, 200)

	def confirmado = S.detalle(
		agente, naveId
	)

	assert confirmado.solicitud.requisitosConfirmados == true

	assert confirmado.requisitos.size() == 4

	assert confirmado.requisitos.every {
		it.clase == 'BASE'
	}

	aprobados++

	// =================================================
	// 08 - CARGAR CUATRO PDF Y ENVIAR.
	// =================================================

	confirmado.requisitos.each { requisito ->

		File archivo = S.generarPdf(
			"S10_11 - ${requisito.codigo}"
		)

		temporales.add(archivo)

		def carga = S.cargarPdf(
			agente,
			naveId,
			requisito.id,
			archivo
		)

		assert carga.getStatusCode() == 200 :
			"No se cargo ${requisito.codigo}"
	}

	def enviar = S.enviar(
		agente, naveId
	)

	verificar('S10_11_08', enviar, 200)

	def enviado = H.json(enviar)

	assert enviado.solicitud.estado == 'EN_REVISION'
	assert enviado.envios.size() == 1
	assert enviado.envios[0].evidencias.size() == 4

	def envioId = enviado.solicitud.ultimoEnvioId

	aprobados++

	// =================================================
	// 09 - FILTROS DESPUES DEL ENVIO.
	// =================================================

	def enRevision = H.json(
		S.listar(agente, 'EN_REVISION')
	)

	def enBorrador = H.json(
		S.listar(agente, 'BORRADOR')
	)

	assert enRevision.any {
		it.naveId == naveId
	}

	assert enRevision.every {
		it.estado == 'EN_REVISION'
	}

	assert !enBorrador.any {
		it.naveId == naveId
	}

	assert enBorrador.every {
		it.estado == 'BORRADOR'
	}

	KeywordUtil.logInfo(
		'S10_11_09 APROBADO | Filtros actualizados.'
	)

	aprobados++

	// =================================================
	// 10 - BLOQUEAR CAMBIOS EN EN_REVISION.
	// =================================================

	def requisito = enviado.requisitos[0]

	File intentoCambio = S.generarPdf(
		'Intento de modificar evidencia en revision'
	)

	temporales.add(intentoCambio)

	verificar(
		'S10_11_10A',
		S.cargarPdf(
			agente,
			naveId,
			requisito.id,
			intentoCambio
		),
		409
	)

	verificar(
		'S10_11_10B',
		S.agregarRequisito(
			dgmm,
			naveId,
			'Requisito fuera de estado',
			'ADICIONAL',
			'Intento de modificacion en revision'
		),
		409
	)

	verificar(
		'S10_11_10C',
		S.enviar(agente, naveId),
		409
	)

	KeywordUtil.logInfo(
		'S10_11_10 APROBADO | ' +
		'Cambios bloqueados en EN_REVISION.'
	)

	aprobados++

	// =================================================
	// 11 - DECISIONES INVALIDAS Y SIN CAMBIOS.
	// =================================================

	def antes = S.detalle(
		dgmm, naveId
	)

	def evidenciaId =
		antes.envios[0].evidencias[0].evidenciaId

	int historialAntes = antes.historial.size()

	verificar(
		'S10_11_11A',
		S.revisar(
			dgmm,
			naveId,
			evidenciaId,
			envioId,
			'DECISION_INVENTADA',
			'Prueba de decision invalida'
		),
		400
	)

	verificar(
		'S10_11_11B',
		S.revisar(
			dgmm,
			naveId,
			evidenciaId,
			envioId,
			'OBSERVAR',
			''
		),
		400
	)

	def despues = S.detalle(
		dgmm, naveId
	)

	assert despues.solicitud.estado == 'EN_REVISION'

	assert despues.solicitud.ultimoEnvioId == envioId

	assert despues.solicitud.id == solicitudId

	assert despues.requisitos.size() == 4

	assert despues.envios.size() == 1

	assert despues.historial.size() == historialAntes

	assert despues.envios[0].evidencias.every {
		it.decision == null
	}

	assert despues.emision == null

	KeywordUtil.logInfo(
		'S10_11_11 APROBADO | ' +
		'Decisiones invalidas rechazadas, ' +
		'historial sin cambios.'
	)

	aprobados++

	// =================================================
	// RESULTADO FINAL.
	// =================================================

	assert aprobados == 11

	KeywordUtil.markPassed(
		"S10_11 aprobado: ${aprobados}/11 escenarios. " +
		"Nave=${naveId}, solicitud=${solicitudId}, " +
		"envio=${envioId}. " +
		"Filtros, ausencia de tecnicos adicionales, " +
		"validaciones y bloqueo de modificaciones " +
		"comprobados."
	)

} finally {

	temporales.each { archivo ->

		if (archivo != null && archivo.exists()) {
			archivo.delete()
		}
	}
}