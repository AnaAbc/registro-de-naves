import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

// =====================================================
// S10_05 - Borrador y catalogo de requisitos.
// 10 escenarios agrupados.
// =====================================================

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')

assert agente != null
assert dgmm != null

int aprobados = 0

// =====================================================
// ESCENARIO 01 - Preparar nave aprobada.
// =====================================================

def naveId = S.prepararNaveAprobada(agente, dgmm)

def inicial = S.detalle(agente, naveId)

assert inicial.habilitada == true
assert inicial.solicitud == null
assert inicial.acciones.contains('CREAR')

KeywordUtil.logInfo(
	"S10_05_01 APROBADO | Nave=${naveId} habilitada."
)

aprobados++

// =====================================================
// ESCENARIO 02 - Crear borrador.
// =====================================================

def respuestaCrear = S.crear(
	agente,
	naveId,
	'CONSTRUCCION'
)

WS.verifyResponseStatusCode(respuestaCrear, 201)

def creado = H.json(respuestaCrear)

assert creado.solicitud != null
assert creado.solicitud.id != null
assert creado.solicitud.estado == 'BORRADOR'
assert creado.solicitud.procedencia == 'CONSTRUCCION'

def solicitudId = creado.solicitud.id

KeywordUtil.logInfo(
	"S10_05_02 APROBADO | Solicitud=${solicitudId} " +
	"| Estado=BORRADOR"
)

aprobados++

// =====================================================
// ESCENARIO 03 - Cuatro requisitos base.
// =====================================================

def detalle = S.detalle(agente, naveId)

assert detalle.requisitos instanceof List

Map requisitosBase = [
	'DESIGNACION_RESIDENTE': false,
	'PROCEDENCIA': false,
	'CUMPLIMIENTO': false,
	'PAGO_SIMULADO': false
]

detalle.requisitos.each { requisito ->

	if (requisitosBase.containsKey(requisito.codigo)) {
		requisitosBase[requisito.codigo] = true

		assert requisito.clase == 'BASE'
		assert requisito.id != null
		assert requisito.nombre
		assert requisito.motivo
	}
}

assert detalle.requisitos.size() == 4 :
	'El borrador debe iniciar con cuatro requisitos.'

assert requisitosBase.values().every { it == true } :
	"Faltan requisitos base: ${requisitosBase}"

assert detalle.solicitud.requisitosConfirmados == false

KeywordUtil.logInfo(
	"S10_05_03 APROBADO | Requisitos base=" +
	"${requisitosBase.keySet()}"
)

aprobados++

// =====================================================
// ESCENARIO 04 - Solicitud duplicada.
// =====================================================

def duplicada = S.crear(
	agente,
	naveId,
	'CONSTRUCCION'
)

WS.verifyResponseStatusCode(duplicada, 409)

def posteriorDuplicado = S.detalle(agente, naveId)

assert posteriorDuplicado.solicitud.id == solicitudId

KeywordUtil.logInfo(
	'S10_05_04 APROBADO | Duplicacion rechazada HTTP 409.'
)

aprobados++

// =====================================================
// ESCENARIO 05 - Enviar sin confirmar catalogo.
// =====================================================

def envioPrematuro = S.enviar(
	agente,
	naveId
)

WS.verifyResponseStatusCode(envioPrematuro, 409)

def despuesEnvio = S.detalle(agente, naveId)

assert despuesEnvio.solicitud.estado == 'BORRADOR'
assert despuesEnvio.envios.isEmpty()

KeywordUtil.logInfo(
	'S10_05_05 APROBADO | Envio sin catalogo rechazado.'
)

aprobados++

// =====================================================
// ESCENARIO 06 - Requisitos tecnico y adicional.
// =====================================================

def tecnico = S.agregarRequisito(
	dgmm,
	naveId,
	'Certificado ficticio de seguridad',
	'TECNICO',
	'Prueba academica de requisito tecnico'
)

WS.verifyResponseStatusCode(tecnico, 200)

def adicional = S.agregarRequisito(
	dgmm,
	naveId,
	'Certificado ficticio adicional',
	'ADICIONAL',
	'Documento adicional solicitado por DGMM para QA'
)

WS.verifyResponseStatusCode(adicional, 200)

def detalleCatalogo = S.detalle(dgmm, naveId)

assert detalleCatalogo.requisitos.size() == 6

assert detalleCatalogo.requisitos.count {
	it.clase == 'TECNICO'
} == 1

assert detalleCatalogo.requisitos.count {
	it.clase == 'ADICIONAL'
} == 1

assert detalleCatalogo.solicitud.requisitosConfirmados == false

KeywordUtil.logInfo(
	'S10_05_06 APROBADO | ' +
	'Agregados requisito tecnico y adicional.'
)

aprobados++

// =====================================================
// ESCENARIO 07 - Confirmacion incorrecta.
// =====================================================

// Existe un requisito TECNICO, por lo que no puede
// declararse que no existen tecnicos adicionales.

def confirmacionInvalida = S.confirmar(
	dgmm,
	naveId,
	true,
	'Declaracion incompatible con el catalogo'
)

WS.verifyResponseStatusCode(confirmacionInvalida, 409)

def despuesError = S.detalle(dgmm, naveId)

assert despuesError.solicitud.requisitosConfirmados == false

KeywordUtil.logInfo(
	'S10_05_07 APROBADO | ' +
	'Confirmacion contradictoria rechazada HTTP 409.'
)

aprobados++

// =====================================================
// ESCENARIO 08 - Confirmar catalogo correctamente.
// =====================================================

def confirmacion = S.confirmar(
	dgmm,
	naveId,
	false,
	'Catalogo academico revisado y confirmado ' +
	'con requisitos tecnicos y adicionales.'
)

WS.verifyResponseStatusCode(confirmacion, 200)

def confirmado = S.detalle(dgmm, naveId)

assert confirmado.solicitud.requisitosConfirmados == true

def versionConfirmada =
	confirmado.solicitud.requisitosVersion

KeywordUtil.logInfo(
	"S10_05_08 APROBADO | Catalogo confirmado " +
	"| Version=${versionConfirmada}"
)

aprobados++

// =====================================================
// ESCENARIO 09 - Invalidar y reconfirmar catalogo.
// =====================================================

def nuevoRequisito = S.agregarRequisito(
	dgmm,
	naveId,
	'Inspeccion ficticia suplementaria',
	'ADICIONAL',
	'Cambio de catalogo para verificar invalidacion'
)

WS.verifyResponseStatusCode(nuevoRequisito, 200)

def invalidado = S.detalle(dgmm, naveId)

assert invalidado.solicitud.requisitosConfirmados == false :
	'Modificar requisitos debe invalidar la confirmacion.'

assert invalidado.solicitud.requisitosVersion >
	   versionConfirmada :
	'La version del catalogo no aumento.'

assert invalidado.requisitos.size() == 7

// Con el catalogo invalidado no puede enviarse.
def envioInvalidado = S.enviar(agente, naveId)

WS.verifyResponseStatusCode(envioInvalidado, 409)

// Confirmar nuevamente.
def reconfirmacion = S.confirmar(
	dgmm,
	naveId,
	false,
	'Catalogo actualizado y reconfirmado por DGMM.'
)

WS.verifyResponseStatusCode(reconfirmacion, 200)

def reconfirmado = S.detalle(dgmm, naveId)

assert reconfirmado.solicitud.requisitosConfirmados == true

KeywordUtil.logInfo(
	'S10_05_09 APROBADO | ' +
	'Cambio invalido confirmacion y exigio reconfirmar.'
)

aprobados++

// =====================================================
// ESCENARIO 10 - No enviar sin PDF.
// =====================================================

def envioSinArchivos = S.enviar(
	agente,
	naveId
)

WS.verifyResponseStatusCode(envioSinArchivos, 409)

def finalDetalle = S.detalle(agente, naveId)

assert finalDetalle.solicitud.estado == 'BORRADOR'

assert finalDetalle.envios.isEmpty() :
	'Se genero un envio pese a la falta de evidencias.'

assert finalDetalle.emision == null :
	'Se genero una emision inesperada.'

assert finalDetalle.requisitos.size() == 7

// Verificar historial de acciones.
List<String> acciones = finalDetalle.historial.collect {
	it.accion
}

assert acciones.contains('CREAR')
assert acciones.contains('DEFINIR_REQUISITO')
assert acciones.contains('CONFIRMAR_REQUISITOS')

KeywordUtil.logInfo(
	'S10_05_10 APROBADO | HTTP 409 sin documentos; ' +
	'borrador e historial conservados.'
)

aprobados++

// =====================================================
// RESULTADO FINAL.
// =====================================================

assert aprobados == 10 :
	"Se aprobaron ${aprobados} de 10 escenarios."

KeywordUtil.markPassed(
	"S10_05 aprobado: ${aprobados}/10 escenarios. " +
	"Nave=${naveId}, solicitud=${solicitudId}. " +
	"Se comprobaron borrador, requisitos base, " +
	"duplicacion, confirmacion, versionado del " +
	"catalogo y bloqueos de envio."
)