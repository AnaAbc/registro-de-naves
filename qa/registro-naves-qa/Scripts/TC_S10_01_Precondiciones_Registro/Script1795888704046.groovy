import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.util.KeywordUtil

String agente = H.login('agente@navesitas.pa')

assert agente != null

// Crear nave que aun no tiene tramite aprobado.
def naveId = H.nave(agente)

assert naveId != null

KeywordUtil.logInfo(
	"S10_01 | Nave ficticia creada: ${naveId}"
)

// 1. Consultar elegibilidad.
def inicial = S.detalle(agente, naveId)

assert inicial.habilitada == false :
	'La nave no aprobada aparece habilitada.'

assert inicial.solicitud == null :
	'La nave tiene una solicitud inesperada.'

assert inicial.motivo :
	'Falta la explicacion de inhabilitacion.'

KeywordUtil.logInfo(
	"S10_01_01 APROBADO | Motivo=${inicial.motivo}"
)

// 2. Intentar crear patente prematuramente.
def respuesta = S.crear(
	agente,
	naveId,
	'CONSTRUCCION'
)

assert respuesta.getStatusCode() == 409 :
	"Se esperaba HTTP 409, obtenido " +
	respuesta.getStatusCode()

KeywordUtil.logInfo(
	'S10_01_02 APROBADO | Creacion prematura rechazada.'
)

// 3. Confirmar que no se creo solicitud.
def posterior = S.detalle(agente, naveId)

assert posterior.solicitud == null :
	'Se creo una solicitud pese al rechazo.'

assert posterior.habilitada == false

KeywordUtil.logInfo(
	'S10_01_03 APROBADO | Sin solicitud persistida.'
)

KeywordUtil.markPassed(
	'S10_01 aprobado: 3 escenarios. ' +
	'Se verificaron elegibilidad, rechazo HTTP 409 ' +
	'y ausencia de creacion de patente.'
)

