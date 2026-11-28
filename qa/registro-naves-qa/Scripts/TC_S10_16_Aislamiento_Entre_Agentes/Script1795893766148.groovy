import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

// =====================================================
// S10_16 - AISLAMIENTO ENTRE AGENTES NAVIEROS
// 8 escenarios agrupados.
// =====================================================

String dueno = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')

assert dueno != null
assert dgmm != null

int aprobados = 0
List<File> temporales = []

def verificar = { String nombre, def respuesta, int esperado ->

	int obtenido = respuesta.getStatusCode()

	assert obtenido == esperado :
		"${nombre}: esperado ${esperado}, obtenido " +
		"${obtenido}. Respuesta=" +
		respuesta.getResponseBodyContent()

	KeywordUtil.logInfo(
		"${nombre} APROBADO | HTTP ${obtenido}"
	)
}

try {

	// =================================================
	// 01 - AUTENTICAR SEGUNDO AGENTE.
	// =================================================

	String ajeno = H.login(
		'agente2.qa@navesitas.pa'
	)

	assert ajeno != null

	assert ajeno != dueno :
		'Las dos cuentas no deben compartir sesion.'

	KeywordUtil.logInfo(
		'S10_16_01 APROBADO | ' +
		'Dos agentes autenticados independientemente.'
	)

	aprobados++

	// =================================================
	// PREPARAR DOS EXPEDIENTES DEL PRIMER AGENTE.
	// =================================================

	// Primer expediente: BORRADOR.
	def naveBorrador = S.prepararNaveAprobada(
		dueno, dgmm
	)

	def crearBorrador = S.crear(
		dueno, naveBorrador, 'CONSTRUCCION'
	)

	WS.verifyResponseStatusCode(crearBorrador, 201)

	assert S.detalle(dueno, naveBorrador)
		.solicitud.estado == 'BORRADOR'

	// Segundo expediente: patente emitida.
	def naveEmitida = S.prepararNaveAprobada(
		dueno, dgmm
	)

	WS.verifyResponseStatusCode(
		S.crear(dueno, naveEmitida, 'CONSTRUCCION'),
		201
	)

	WS.verifyResponseStatusCode(
		S.confirmar(
			dgmm,
			naveEmitida,
			true,
			'Caso QA sin requisitos tecnicos adicionales.'
		),
		200
	)

	def requisitos = S.detalle(
		dueno, naveEmitida
	).requisitos

	assert requisitos.size() == 4

	requisitos.each { requisito ->

		File archivo = S.generarPdf(
			"Prueba aislamiento - ${requisito.codigo}"
		)

		temporales.add(archivo)

		WS.verifyResponseStatusCode(
			S.cargarPdf(
				dueno,
				naveEmitida,
				requisito.id,
				archivo
			),
			200
		)
	}

	def envio = S.enviar(dueno, naveEmitida)

	WS.verifyResponseStatusCode(envio, 200)

	def enviado = H.json(envio)

	def envioId = enviado.solicitud.ultimoEnvioId

	enviado.envios[0].evidencias.each { evidencia ->

		WS.verifyResponseStatusCode(
			S.revisar(
				dgmm,
				naveEmitida,
				evidencia.evidenciaId,
				envioId,
				'APROBAR',
				'Aprobacion ficticia de seguridad'
			),
			200
		)
	}

	WS.verifyResponseStatusCode(
		S.aprobar(dgmm, naveEmitida, envioId),
		200
	)

	def patenteEmitida = S.detalle(
		dueno, naveEmitida
	)

	assert patenteEmitida.solicitud.estado == 'APROBADA'
	assert patenteEmitida.emision != null

	// Generar el PDF definitivo antes de intentar
	// acceder desde la cuenta ajena.
	WS.verifyResponseStatusCode(
		S.descargarPatente(dueno, naveEmitida),
		200
	)

	def evidenciaId = patenteEmitida
		.requisitos[0].evidenciaId

	assert evidenciaId != null

	KeywordUtil.logInfo(
		"DATOS QA | Borrador=${naveBorrador}, " +
		"Emitida=${naveEmitida}, envio=${envioId}"
	)

	// Guardar estado antes de los intentos ajenos.
	def borradorAntes = S.detalle(
		dueno, naveBorrador
	)

	def emitidaAntes = S.detalle(
		dueno, naveEmitida
	)

	// =================================================
	// 02 - IMPEDIR CONSULTA DE PATENTES AJENAS.
	// =================================================

	verificar(
		'S10_16_02A',
		S.consultar(ajeno, naveBorrador),
		403
	)

	verificar(
		'S10_16_02B',
		S.consultar(ajeno, naveEmitida),
		403
	)

	KeywordUtil.logInfo(
		'S10_16_02 APROBADO | ' +
		'No puede consultar expedientes ajenos.'
	)

	aprobados++

	// =================================================
	// 03 - IMPEDIR CREACION EN NAVE AJENA.
	// =================================================

	verificar(
		'S10_16_03',
		S.crear(
			ajeno,
			naveBorrador,
			'CONSTRUCCION'
		),
		403
	)

	aprobados++

	// =================================================
	// 04 - IMPEDIR CARGA DE PDF EN NAVE AJENA.
	// =================================================

	File intentoPdf = S.generarPdf(
		'Intento de carga de un agente ajeno'
	)

	temporales.add(intentoPdf)

	def requisitoAjeno = borradorAntes.requisitos[0]

	verificar(
		'S10_16_04',
		S.cargarPdf(
			ajeno,
			naveBorrador,
			requisitoAjeno.id,
			intentoPdf
		),
		403
	)

	aprobados++

	// =================================================
	// 05 - IMPEDIR ENVIO DE EXPEDIENTE AJENO.
	// =================================================

	verificar(
		'S10_16_05',
		S.enviar(ajeno, naveBorrador),
		403
	)

	aprobados++

	// =================================================
	// 06 - IMPEDIR DESCARGAS AJENAS.
	// =================================================

	verificar(
		'S10_16_06A',
		S.descargarPatente(
			ajeno, naveEmitida
		),
		403
	)

	verificar(
		'S10_16_06B',
		S.descargarEvidencia(
			ajeno,
			naveEmitida,
			evidenciaId
		),
		403
	)

	KeywordUtil.logInfo(
		'S10_16_06 APROBADO | ' +
		'Patente y evidencia protegidas.'
	)

	aprobados++

	// =================================================
	// 07 - LISTADO SIN SOLICITUDES AJENAS.
	// =================================================

	def respuestaLista = S.listar(ajeno)

	verificar(
		'S10_16_07',
		respuestaLista,
		200
	)

	def listado = H.json(respuestaLista)

	assert listado instanceof List

	assert !listado.any {
		it.naveId == naveBorrador ||
		it.naveId == naveEmitida
	} :
		'El listado revela expedientes ajenos.'

	// Verificar tambien el filtro de aprobadas.
	def listaAprobadas = S.listar(
		ajeno, 'APROBADA'
	)

	WS.verifyResponseStatusCode(
		listaAprobadas, 200
	)

	assert !H.json(listaAprobadas).any {
		it.naveId == naveEmitida
	}

	aprobados++

	// =================================================
	// 08 - COMPROBAR AUSENCIA DE MODIFICACIONES.
	// =================================================

	def borradorDespues = S.detalle(
		dueno, naveBorrador
	)

	def emitidaDespues = S.detalle(
		dueno, naveEmitida
	)

	assert borradorDespues.solicitud.id ==
		borradorAntes.solicitud.id

	assert borradorDespues.solicitud.estado == 'BORRADOR'

	assert borradorDespues.requisitos.size() ==
		borradorAntes.requisitos.size()

	assert borradorDespues.historial.size() ==
		borradorAntes.historial.size()

	assert borradorDespues.envios.isEmpty()

	assert borradorDespues.emision == null

	assert emitidaDespues.solicitud.id ==
		emitidaAntes.solicitud.id

	assert emitidaDespues.solicitud.estado == 'APROBADA'

	assert emitidaDespues.emision.numero ==
		emitidaAntes.emision.numero

	assert emitidaDespues.emision.hashSha256 ==
		emitidaAntes.emision.hashSha256

	assert emitidaDespues.historial.size() ==
		emitidaAntes.historial.size()

	assert emitidaDespues.envios.size() ==
		emitidaAntes.envios.size()

	KeywordUtil.logInfo(
		'S10_16_08 APROBADO | ' +
		'Los intentos ajenos no modificaron expedientes.'
	)

	aprobados++

	// =================================================
	// RESULTADO FINAL.
	// =================================================

	assert aprobados == 8

	KeywordUtil.markPassed(
		"S10_16 aprobado: ${aprobados}/8 escenarios. " +
		"Borrador=${naveBorrador}, " +
		"Patente emitida=${naveEmitida}. " +
		"Se verifico el aislamiento entre " +
		"dos agentes navieros y la proteccion " +
		"de consultas, archivos y operaciones."
	)

} finally {

	temporales.each { archivo ->

		if (archivo != null && archivo.exists()) {
			archivo.delete()
		}
	}
}

