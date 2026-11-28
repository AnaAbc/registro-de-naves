import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

// =====================================================
// S10_04 - Aprobar registro y habilitar patente.
// Utiliza una nave nueva e independiente.
// =====================================================

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')

assert agente != null
assert dgmm != null

int aprobados = 0

// =====================================================
// ESCENARIO 1 - Crear expediente.
// =====================================================

def naveId = H.nave(agente, [
	tipo: 'CARGA',
	servicio: 'INTERNACIONAL',
	eslora: 23.99,
	tonelajeBruto: 499
])

assert naveId != null

H.preparar(agente, naveId)

KeywordUtil.logInfo(
	"S10_04_01 APROBADO | Nave ID=${naveId} | " +
	"Propietario y residente registrados."
)

aprobados++

// =====================================================
// ESCENARIO 2 - Cargar documentos HU-07.
// =====================================================

List<String> tipos = [
	'CERTIFICADO_PROPIEDAD',
	'PODER_NOTARIAL'
]

tipos.each { tipo ->
	H.cargar(agente, naveId, tipo)
}

def respuestaDocumentos = H.pedir(
	dgmm,
	"/api/naves/${naveId}/documentos"
)

WS.verifyResponseStatusCode(respuestaDocumentos, 200)

def documentos = H.json(respuestaDocumentos)

assert documentos instanceof List

Map documentosPorTipo = [:]

tipos.each { tipo ->

	def candidatos = documentos.findAll { documento ->

		documento.tipo == tipo &&
		documento.estado == 'PENDIENTE' &&
		documento.vigente != false
	}

	assert candidatos.size() == 1 :
		"Se esperaba un documento pendiente vigente " +
		"de tipo ${tipo}. Encontrados: ${candidatos.size()}"

	documentosPorTipo[tipo] = candidatos[0]
}

KeywordUtil.logInfo(
	"S10_04_02 APROBADO | " +
	"Documentos identificados: ${documentosPorTipo.keySet()}"
)

aprobados++

// =====================================================
// ESCENARIO 3 - Admitir expediente.
// =====================================================

def admision = H.accion(
	dgmm,
	naveId,
	'ADMITIR'
)

WS.verifyResponseStatusCode(admision, 200)

def tramiteAdmitido = H.json(
	H.pedir(dgmm, "/api/naves/${naveId}/tramite")
)

assert tramiteAdmitido.estado == 'EN_REVISION' :
	"Estado inesperado: ${tramiteAdmitido.estado}"

KeywordUtil.logInfo(
	'S10_04_03 APROBADO | Registro en EN_REVISION.'
)

aprobados++

// =====================================================
// ESCENARIO 4 - Aprobar documentos.
// =====================================================

tipos.each { tipo ->

	def documento = documentosPorTipo[tipo]

	def respuesta = H.pedir(
		dgmm,
		"/api/naves/${naveId}/documentos/" +
		"${documento.id}/revision",
		[
			decision: 'APROBAR',
			observacion: 'Documento ficticio revisado para QA Sprint 10'
		]
	)

	KeywordUtil.logInfo(
		"Revisión ${tipo} | Documento=${documento.id} " +
		"| HTTP=${respuesta.getStatusCode()}"
	)

	WS.verifyResponseStatusCode(respuesta, 200)

	def resultado = H.json(respuesta)

	assert resultado.estado == 'APROBADO' :
		"${tipo}: estado esperado APROBADO, " +
		"obtenido ${resultado.estado}"

	KeywordUtil.logInfo(
		"S10_04_04 | ${tipo} aprobado correctamente."
	)
}

KeywordUtil.logInfo(
	'S10_04_04 APROBADO | Ambos documentos aprobados.'
)

aprobados++

// =====================================================
// ESCENARIO 5 - Aprobar registro.
// =====================================================

def aprobacion = H.accion(
	dgmm,
	naveId,
	'APROBAR'
)

WS.verifyResponseStatusCode(aprobacion, 200)

def tramiteFinal = H.json(
	H.pedir(dgmm, "/api/naves/${naveId}/tramite")
)

assert tramiteFinal.estado == 'APROBADA' :
	"El tramite no quedo aprobado: ${tramiteFinal.estado}"

KeywordUtil.logInfo(
	'S10_04_05 APROBADO | Trámite de registro APROBADA.'
)

aprobados++

// =====================================================
// ESCENARIO 6 - Verificar habilitacion de patente.
// =====================================================

def patente = S.detalle(
	agente,
	naveId
)

assert patente.habilitada == true :
	"La nave no esta habilitada. Motivo=${patente.motivo}"

assert patente.solicitud == null :
	'La nave ya tiene una solicitud de patente inesperada.'

assert patente.acciones.contains('CREAR') :
	'No se permite crear la patente de una nave aprobada.'

KeywordUtil.logInfo(
	'S10_04_06 APROBADO | Nave habilitada para patente.'
)

aprobados++

// =====================================================
// ESCENARIO 7 - Verificar historial del registro.
// =====================================================

def respuestaHistorial = H.pedir(
	dgmm,
	"/api/naves/${naveId}/tramite/historial"
)

WS.verifyResponseStatusCode(respuestaHistorial, 200)

def historial = H.json(respuestaHistorial)

assert historial instanceof List

assert historial.any { evento ->
	evento.accion == 'APROBAR'
} :
	'El historial no registra la accion APROBAR.'

KeywordUtil.logInfo(
	'S10_04_07 APROBADO | Evento APROBAR encontrado.'
)

aprobados++

// =====================================================
// RESULTADO FINAL.
// =====================================================

assert aprobados == 7

KeywordUtil.markPassed(
	"S10_04 aprobado: ${aprobados}/7 escenarios. " +
	"Registro aprobado, documentos aprobados, " +
	"historial verificado y nave habilitada " +
	"para patente provisional. Nave ID=${naveId}"
)