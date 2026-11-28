import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

// =====================================================
// S10_09 - PERMISOS Y SEGURIDAD POR ROL
// 15 escenarios agrupados.
// =====================================================

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')
String auditor = H.login('auditor@navesitas.pa')
String admin = H.login('admin@navesitas.pa')

assert agente != null
assert dgmm != null
assert auditor != null
assert admin != null

int aprobados = 0

// Verifica el codigo HTTP de una operacion.
def verificar = { String escenario, def respuesta,
				  int esperado ->

	int obtenido = respuesta.getStatusCode()

	assert obtenido == esperado :
		"${escenario}: esperado HTTP ${esperado}, " +
		"obtenido HTTP ${obtenido}. " +
		"Respuesta=${respuesta.getResponseBodyContent()}"

	KeywordUtil.logInfo(
		"${escenario} APROBADO | HTTP ${obtenido}"
	)

	aprobados++
}

// =====================================================
// PREPARACION DE DATOS.
// =====================================================

def naveId = S.prepararNaveAprobada(
	agente, dgmm
)

def creacion = S.crear(
	agente,
	naveId,
	'CONSTRUCCION'
)

WS.verifyResponseStatusCode(creacion, 201)

def inicial = H.json(creacion)

assert inicial.solicitud.estado == 'BORRADOR'
assert inicial.requisitos.size() == 4

def solicitudId = inicial.solicitud.id

def requisitoId = inicial.requisitos[0].id

KeywordUtil.logInfo(
	"S10_09 | Nave=${naveId} | Solicitud=${solicitudId}"
)

// Guardar estado inicial.
def antes = S.detalle(agente, naveId)

int requisitosAntes = antes.requisitos.size()
int eventosAntes = antes.historial.size()
int enviosAntes = antes.envios.size()
def versionAntes = antes.solicitud.requisitosVersion

// =====================================================
// 01 - AGENTE DUEÑO PUEDE CONSULTAR.
// =====================================================

verificar(
	'S10_09_01',
	S.consultar(agente, naveId),
	200
)

// =====================================================
// 02 - DGMM PUEDE CONSULTAR.
// =====================================================

verificar(
	'S10_09_02',
	S.consultar(dgmm, naveId),
	200
)

// =====================================================
// 03 - AUDITOR PUEDE CONSULTAR.
// =====================================================

verificar(
	'S10_09_03',
	S.consultar(auditor, naveId),
	200
)

// =====================================================
// 04 - ADMINISTRADOR NO PUEDE CONSULTAR.
// =====================================================

verificar(
	'S10_09_04',
	S.consultar(admin, naveId),
	403
)

// =====================================================
// 05 - USUARIO ANONIMO NO PUEDE CONSULTAR.
// =====================================================

verificar(
	'S10_09_05',
	S.consultar(null, naveId),
	401
)

// =====================================================
// 06 - DGMM NO PUEDE CREAR PATENTE.
// =====================================================

verificar(
	'S10_09_06',
	S.crear(dgmm, naveId, 'CONSTRUCCION'),
	403
)

// =====================================================
// 07 - AUDITOR NO PUEDE CREAR PATENTE.
// =====================================================

verificar(
	'S10_09_07',
	S.crear(auditor, naveId, 'CONSTRUCCION'),
	403
)

// =====================================================
// 08 - AGENTE NO DEFINE REQUISITOS.
// =====================================================

verificar(
	'S10_09_08',
	S.agregarRequisito(
		agente,
		naveId,
		'Requisito no autorizado',
		'TECNICO',
		'Intento de configuracion sin permiso'
	),
	403
)

// =====================================================
// 09 - AUDITOR NO DEFINE REQUISITOS.
// =====================================================

verificar(
	'S10_09_09',
	S.agregarRequisito(
		auditor,
		naveId,
		'Requisito de auditor',
		'ADICIONAL',
		'Intento de escritura del auditor'
	),
	403
)

// =====================================================
// 10 - AUDITOR NO CONFIRMA CATALOGO.
// =====================================================

verificar(
	'S10_09_10',
	S.confirmar(
		auditor,
		naveId,
		true,
		'Confirmacion no autorizada'
	),
	403
)

// =====================================================
// 11 - DGMM NO ENVIA COMO AGENTE.
// =====================================================

verificar(
	'S10_09_11',
	S.enviar(dgmm, naveId),
	403
)

// =====================================================
// 12 - AUDITOR NO REVISA EVIDENCIAS.
// =====================================================

// El servicio comprueba el rol antes de exigir
// que el expediente este EN_REVISION.
verificar(
	'S10_09_12',
	S.revisar(
		auditor,
		naveId,
		1,
		1,
		'APROBAR',
		'Intento de revision no autorizado'
	),
	403
)

// =====================================================
// 13 - AGENTE NO APRUEBA LA PATENTE.
// =====================================================

verificar(
	'S10_09_13',
	S.aprobar(agente, naveId, 1),
	403
)

// =====================================================
// 14 - ADMINISTRADOR NO CONSULTA LISTADO.
// =====================================================

verificar(
	'S10_09_14',
	S.listar(admin),
	403
)

// =====================================================
// 15 - OPERACIONES DENEGADAS NO MODIFICAN DATOS.
// =====================================================

def despues = S.detalle(agente, naveId)

assert despues.solicitud.id == solicitudId
assert despues.solicitud.estado == 'BORRADOR'

assert despues.solicitud.requisitosVersion ==
	   versionAntes

assert despues.solicitud.requisitosConfirmados == false

assert despues.requisitos.size() == requisitosAntes
assert despues.envios.size() == enviosAntes
assert despues.historial.size() == eventosAntes

assert despues.emision == null

// Comprobar que tampoco se alteraron los requisitos.
assert despues.requisitos.collect { it.id } ==
	   antes.requisitos.collect { it.id }

KeywordUtil.logInfo(
	'S10_09_15 APROBADO | ' +
	'Las operaciones denegadas no modificaron ' +
	'la solicitud, requisitos ni historial.'
)

aprobados++

// =====================================================
// RESULTADO GENERAL.
// =====================================================

assert aprobados == 15 :
	"Se aprobaron ${aprobados} de 15 escenarios."

KeywordUtil.markPassed(
	"S10_09 aprobado: ${aprobados}/15 escenarios. " +
	"Nave=${naveId}, solicitud=${solicitudId}. " +
	"Se verificaron permisos de agente, DGMM, " +
	"auditor, administrador y usuario anonimo, " +
	"sin modificaciones no autorizadas."
)