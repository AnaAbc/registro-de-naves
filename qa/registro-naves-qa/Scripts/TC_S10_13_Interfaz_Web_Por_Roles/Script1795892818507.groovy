import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType
import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS

// =====================================================
// S10_13 - INTERFAZ WEB POR ROLES
// 8 escenarios agrupados.
// =====================================================

String BASE = 'http://localhost:8080'
String clave = System.getenv('NAVESITAS_CLAVE') ?:
	'Navesitas2026*'

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')
String auditor = H.login('auditor@navesitas.pa')

assert agente != null
assert dgmm != null
assert auditor != null

int aprobados = 0
File archivo = null

def css = { String selector ->
	TestObject objeto = new TestObject(selector)
	objeto.addProperty(
		'css',
		ConditionType.EQUALS,
		selector
	)
	return objeto
}

// Cada rol inicia una sesion nueva en el navegador.
def iniciarWeb = { String correo, def naveId ->

	WebUI.openBrowser('')
	WebUI.maximizeWindow()

	WebUI.navigateToUrl(BASE + '/login.html')

	WebUI.waitForElementVisible(
		css('#form-login'), 15
	)

	WebUI.setText(css('#correo'), correo)
	WebUI.setText(css('#password'), clave)
	WebUI.click(css('#btn-entrar'))

	WebUI.waitForPageLoad(15)

	WebUI.navigateToUrl(
		BASE +
		"/patente-provisional.html?naveId=${naveId}"
	)

	WebUI.waitForElementVisible(
		css('#contenido-patente'), 15
	)

	assert !WebUI.getUrl().contains('/login.html') :
		"No se inicio sesion web para ${correo}"
}

// Comprueba mediante API que el navegador ya
// produjo el cambio esperado.
def esperarDetalle = { String cookie, def naveId,
					   Closure condicion ->

	def detalle = null

	for (int i = 0; i < 15; i++) {

		detalle = S.detalle(cookie, naveId)

		if (condicion(detalle)) {
			return detalle
		}

		WebUI.delay(1)
	}

	assert false :
		'La operacion web no produjo el cambio esperado.'
}

try {

	// =================================================
	// 01 - PREPARAR EXPEDIENTE.
	// =================================================

	def naveId = S.prepararNaveAprobada(
		agente, dgmm
	)

	def crear = S.crear(
		agente, naveId, 'CONSTRUCCION'
	)

	WS.verifyResponseStatusCode(crear, 201)

	def borrador = H.json(crear)

	assert borrador.solicitud.estado == 'BORRADOR'
	assert borrador.requisitos.size() == 4

	KeywordUtil.logInfo(
		"S10_13_01 APROBADO | Nave=${naveId}"
	)

	aprobados++

	// =================================================
	// 02 - DGMM AGREGA REQUISITO DESDE CHROME.
	// =================================================

	iniciarWeb('revisor@navesitas.pa', naveId)

	WebUI.waitForElementVisible(
		css('form[data-pp="requisito"]'), 15
	)

	WebUI.setText(
		css('form[data-pp="requisito"] [name="nombre"]'),
		'Certificado tecnico web QA'
	)

	WebUI.selectOptionByValue(
		css('form[data-pp="requisito"] [name="clase"]'),
		'TECNICO',
		false
	)

	WebUI.setText(
		css('form[data-pp="requisito"] [name="motivo"]'),
		'Requisito ficticio definido desde navegador'
	)

	WebUI.click(
		css('form[data-pp="requisito"] button')
	)

	def conTecnico = esperarDetalle(
		dgmm, naveId
	) { d ->
		d.requisitos.any {
			it.nombre == 'Certificado tecnico web QA'
		}
	}

	assert conTecnico.requisitos.size() == 5
	assert conTecnico.solicitud.requisitosConfirmados == false

	KeywordUtil.logInfo(
		'S10_13_02 APROBADO | ' +
		'DGMM agrego requisito desde la interfaz.'
	)

	aprobados++

	// =================================================
	// 03 - DGMM CONFIRMA CATALOGO DESDE CHROME.
	// =================================================

	WebUI.waitForElementVisible(
		css('form[data-pp="confirmar"]'), 15
	)

	// Hay un requisito tecnico, por lo que la
	// declaracion de ausencia debe quedar desmarcada.
	WebUI.verifyElementNotChecked(
		css('form[data-pp="confirmar"] ' +
			'[name="sinTecnicosAdicionales"]'),
		5
	)

	WebUI.setText(
		css('form[data-pp="confirmar"] [name="motivo"]'),
		'Catalogo tecnico revisado y confirmado ' +
		'desde la interfaz web por DGMM.'
	)

	WebUI.click(
		css('form[data-pp="confirmar"] button')
	)

	def confirmado = esperarDetalle(
		dgmm, naveId
	) { d ->
		d.solicitud.requisitosConfirmados == true
	}

	assert confirmado.requisitos.size() == 5

	assert confirmado.historial.any {
		it.accion == 'CONFIRMAR_REQUISITOS'
	}

	KeywordUtil.logInfo(
		'S10_13_03 APROBADO | ' +
		'Catalogo confirmado desde Chrome.'
	)

	aprobados++

	// Cerrar sesion de DGMM.
	WebUI.closeBrowser()

	// =================================================
	// 04 - AGENTE VISUALIZA CINCO REQUISITOS.
	// =================================================

	iniciarWeb('agente@navesitas.pa', naveId)

	WebUI.waitForElementVisible(
		css('form[data-pp="cargar"]'), 15
	)

	def formularios = WebUI.findWebElements(
		css('form[data-pp="cargar"]'), 10
	)

	assert formularios.size() == 5 :
		'El agente no visualiza los cinco requisitos.'

	WebUI.verifyElementNotPresent(
		css('form[data-pp="requisito"]'), 3
	)

	WebUI.verifyElementNotPresent(
		css('form[data-pp="confirmar"]'), 3
	)

	KeywordUtil.logInfo(
		'S10_13_04 APROBADO | ' +
		'Agente ve cinco formularios sin permisos DGMM.'
	)

	aprobados++

	// =================================================
	// 05 - CARGAR PDF DESDE LA INTERFAZ.
	// =================================================

	def requisito = confirmado.requisitos.find {
		it.codigo == 'DESIGNACION_RESIDENTE'
	}

	assert requisito != null

	archivo = S.generarPdf(
		'Designacion ficticia cargada desde Chrome'
	)

	String selectorFormulario =
		"form[data-pp='cargar'][data-rid='${requisito.id}']"

	WebUI.waitForElementVisible(
		css(selectorFormulario), 15
	)

	WebUI.uploadFile(
		css(selectorFormulario + ' input[name="archivo"]'),
		archivo.absolutePath
	)

	WebUI.click(
		css(selectorFormulario + ' button')
	)

	def cargado = esperarDetalle(
		agente, naveId
	) { d ->
		d.requisitos.any {
			it.id == requisito.id &&
			it.evidenciaId != null
		}
	}

	def requisitoCargado = cargado.requisitos.find {
		it.id == requisito.id
	}

	assert requisitoCargado.evidenciaId != null

	KeywordUtil.logInfo(
		"S10_13_05 APROBADO | " +
		"PDF cargado desde Chrome. " +
		"Evidencia=${requisitoCargado.evidenciaId}"
	)

	aprobados++

	// =================================================
	// 06 - COMPROBAR PERSISTENCIA E INTEGRIDAD.
	// =================================================

	String hashOriginal = S.sha256(archivo)

	assert requisitoCargado.hashSha256
		.equalsIgnoreCase(hashOriginal)

	WebUI.refresh()

	WebUI.waitForElementVisible(
		css('#contenido-patente'), 15
	)

	def persistente = S.detalle(agente, naveId)

	def evidenciaPersistente = persistente.requisitos.find {
		it.id == requisito.id
	}

	assert evidenciaPersistente.evidenciaId ==
		requisitoCargado.evidenciaId

	assert evidenciaPersistente.hashSha256
		.equalsIgnoreCase(hashOriginal)

	assert persistente.solicitud.estado == 'BORRADOR'

	KeywordUtil.logInfo(
		'S10_13_06 APROBADO | ' +
		'Documento persistente y SHA-256 correcto.'
	)

	aprobados++

	WebUI.closeBrowser()

	// =================================================
	// 07 - AUDITOR CONSULTA SIN CONTROLES DE EDICION.
	// =================================================

	def antesAuditor = S.detalle(agente, naveId)

	iniciarWeb('auditor@navesitas.pa', naveId)

	WebUI.waitForElementVisible(
		css('#contenido-patente'), 15
	)

	WebUI.verifyElementNotPresent(
		css('form[data-pp="crear"]'), 3
	)

	WebUI.verifyElementNotPresent(
		css('form[data-pp="cargar"]'), 3
	)

	WebUI.verifyElementNotPresent(
		css('form[data-pp="requisito"]'), 3
	)

	WebUI.verifyElementNotPresent(
		css('form[data-pp="confirmar"]'), 3
	)

	WebUI.verifyElementNotPresent(
		css('form[data-pp="enviar"]'), 3
	)

	WebUI.verifyElementNotPresent(
		css('form[data-pp="revision"]'), 3
	)

	WebUI.verifyElementNotPresent(
		css('form[data-pp="aprobar"]'), 3
	)

	def detalleAuditor = S.detalle(auditor, naveId)

	assert detalleAuditor.solicitud.id ==
		antesAuditor.solicitud.id

	assert detalleAuditor.requisitos.size() == 5

	KeywordUtil.logInfo(
		'S10_13_07 APROBADO | ' +
		'Auditor consulta sin formularios de modificacion.'
	)

	aprobados++

	// =================================================
	// 08 - IMPEDIR ESCRITURAS DEL AUDITOR.
	// =================================================

	def intento = S.agregarRequisito(
		auditor,
		naveId,
		'Requisito indebido de auditor',
		'ADICIONAL',
		'Intento no autorizado'
	)

	WS.verifyResponseStatusCode(intento, 403)

	def despuesAuditor = S.detalle(agente, naveId)

	assert despuesAuditor.requisitos.size() ==
		antesAuditor.requisitos.size()

	assert despuesAuditor.historial.size() ==
		antesAuditor.historial.size()

	assert despuesAuditor.solicitud.estado == 'BORRADOR'

	assert despuesAuditor.solicitud.requisitosVersion ==
		antesAuditor.solicitud.requisitosVersion

	KeywordUtil.logInfo(
		'S10_13_08 APROBADO | ' +
		'Auditor sin permisos de escritura.'
	)

	aprobados++

	// =================================================
	// RESULTADO GENERAL.
	// =================================================

	assert aprobados == 8

	KeywordUtil.markPassed(
		"S10_13 aprobado: ${aprobados}/8 escenarios. " +
		"Nave=${naveId}. Se verificaron formularios " +
		"DGMM, confirmacion web, carga de PDF desde " +
		"Chrome, persistencia y auditor de solo lectura."
	)

} finally {

	try {
		WebUI.closeBrowser()
	} catch (Exception ignorada) {
		// El navegador puede haberse cerrado ya.
	}

	if (archivo != null && archivo.exists()) {
		archivo.delete()
	}
}
