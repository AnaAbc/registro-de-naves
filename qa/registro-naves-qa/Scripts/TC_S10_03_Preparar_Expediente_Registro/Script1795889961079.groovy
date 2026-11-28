import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')

assert agente != null
assert dgmm != null

// 1. Crear nave con medidas inferiores a los umbrales.
def naveId = H.nave(agente, [
	tipo: 'CARGA',
	servicio: 'INTERNACIONAL',
	eslora: 23.99,
	tonelajeBruto: 499
])

KeywordUtil.logInfo("S10_03 | Nave creada: ${naveId}")

// 2. Registrar propietario y agente residente.
H.preparar(agente, naveId)

KeywordUtil.logInfo(
	'S10_03_01 APROBADO | Propietario y residente registrados.'
)

// 3. Consultar requisitos del registro.
def respuesta = H.pedir(
	agente,
	"/api/naves/${naveId}/documentos/requisitos"
)

WS.verifyResponseStatusCode(respuesta, 200)

def requisitos = H.json(respuesta).collectEntries {
	[(it.tipo): it.estado]
}

assert requisitos.CERTIFICADO_PROPIEDAD == 'OBLIGATORIO'
assert requisitos.PODER_NOTARIAL == 'OBLIGATORIO'
assert requisitos.ITC == 'NO_APLICA'
assert requisitos.SMC == 'NO_APLICA'

KeywordUtil.logInfo(
	'S10_03_02 APROBADO | Requisitos documentales correctos.'
)

// 4. Cargar documentos obligatorios de HU-07.
H.cargar(agente, naveId, 'CERTIFICADO_PROPIEDAD')
H.cargar(agente, naveId, 'PODER_NOTARIAL')

KeywordUtil.logInfo(
	'S10_03_03 APROBADO | Dos documentos cargados.'
)

// 5. DGMM admite el expediente.
def admision = H.accion(
	dgmm,
	naveId,
	'ADMITIR'
)

WS.verifyResponseStatusCode(admision, 200)

KeywordUtil.logInfo(
	'S10_03_04 APROBADO | Expediente admitido.'
)

// 6. Consultar el estado actual.
def tramite = H.json(
	H.pedir(dgmm, "/api/naves/${naveId}/tramite")
)

assert tramite.estado == 'EN_REVISION' :
	"Estado inesperado: ${tramite.estado}"

KeywordUtil.logInfo(
	"S10_03_05 APROBADO | Estado=${tramite.estado}"
)

// 7. Comprobar que la patente sigue inhabilitada.
def patente = S.detalle(agente, naveId)

assert patente.habilitada == false
assert patente.solicitud == null

KeywordUtil.logInfo(
	'S10_03_06 APROBADO | Patente inhabilitada hasta aprobar registro.'
)

KeywordUtil.markPassed(
	'S10_03 aprobado: expediente preparado, ' +
	'documentos cargados y tramite en revision. ' +
	"Nave ID=${naveId}"
)