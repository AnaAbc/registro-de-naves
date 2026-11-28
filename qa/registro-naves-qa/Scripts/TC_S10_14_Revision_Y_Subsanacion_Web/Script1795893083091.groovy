import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType
import com.kms.katalon.core.util.KeywordUtil

// =====================================================
// S10_14 - REVISION Y SUBSANACION DESDE WEB UI
// 8 escenarios agrupados.
// =====================================================

String BASE = 'http://localhost:8080'

String clave = System.getenv('NAVESITAS_CLAVE') ?:
	'Navesitas2026*'

String agente = H.login('agente@navesitas.pa')
String dgmm = H.login('revisor@navesitas.pa')

assert agente != null
assert dgmm != null

int aprobados = 0
List<File> temporales = []

def css = { String selector ->

	TestObject objeto = new TestObject(selector)

	objeto.addProperty(
		'css',
		ConditionType.EQUALS,
		selector
	)

	return objeto
}

// Iniciar una sesion web independiente.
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

	assert !WebUI.getUrl().contains('/login.html')
}

// Esperar una condicion persistida en el servidor.
def esperar = { String cookie,
				def naveId,
				Closure condicion ->

	for (int i = 0; i < 15; i++) {

		def detalle = S.detalle(cookie, naveId)

		if (condicion(detalle)) {
			return detalle
		}

		WebUI.delay(1)
	}

	assert false :
		'No se completo el cambio esperado en el servidor.'
}

try {

	// =================================================
	// 01 - PREPARAR EXPEDIENTE Y PRIMER ENVIO.
	// =================================================

	def naveId = S.prepararNaveAprobada(
		agente, dgmm
	)

	def crear = S.crear(
		agente,
		naveId,
		'CONSTRUCCION'
	)

	WS.verifyResponseStatusCode(crear, 201)

	def confirmar = S.confirmar(
		dgmm,
		naveId,
		true,
		'Este expediente ficticio no necesita ' +
		'certificados tecnicos adicionales.'
	)

	WS.verifyResponseStatusCode(confirmar, 200)

	def borrador = S.detalle(agente, naveId)

	assert borrador.requisitos.size() == 4
	assert borrador.solicitud.requisitosConfirmados

	borrador.requisitos.each { requisito ->

		File archivo = S.generarPdf(
			"Documento inicial S10_14 - ${requisito.codigo}"
		)

		temporales.add(archivo)

		def carga = S.cargarPdf(
			agente,
			naveId,
			requisito.id,
			archivo
		)

		WS.verifyResponseStatusCode(carga, 200)
	}

	def primerEnvio = S.enviar(
		agente, naveId
	)

	WS.verifyResponseStatusCode(primerEnvio, 200)

	def enviado = H.json(primerEnvio)

	assert enviado.solicitud.estado == 'EN_REVISION'
	assert enviado.envios.size() == 1

	def envioId1 = enviado.solicitud.ultimoEnvioId

	def evidencias1 = enviado.envios[0].evidencias

	assert evidencias1.size() == 4

	KeywordUtil.logInfo(
		"S10_14_01 APROBADO | Nave=${naveId} " +
		"| Envio=${envioId1}"
	)

	aprobados++

	// =================================================
	// 02 - DGMM VE CUATRO FORMULARIOS DE REVISION.
	// =================================================

	iniciarWeb('revisor@navesitas.pa', naveId)

	WebUI.waitForElementVisible(
		css('form[data-pp="revision"]'), 15
	)

	def formularios = WebUI.findWebElements(
		css('form[data-pp="revision"]'), 10
	)

	assert formularios.size() == 4 :
		'DGMM no visualiza cuatro revisiones.'

	KeywordUtil.logInfo(
		'S10_14_02 APROBADO | ' +
		'DGMM ve cuatro formularios documentales.'
	)

	aprobados++

	// =================================================
	// 03 - DGMM APRUEBA TRES DESDE CHROME.
	// =================================================

	def aprobables = evidencias1.take(3)

	aprobables.each { evidencia ->

		String selector =
			"form[data-pp='revision']" +
			"[data-eid='${evidencia.evidenciaId}']"

		WebUI.waitForElementVisible(
			css(selector), 15
		)

		WebUI.selectOptionByValue(
			css(selector + ' select[name="decision"]'),
			'APROBAR',
			false
		)

		WebUI.setText(
			css(selector + ' textarea[name="observacion"]'),
			'Documento ficticio aprobado desde Chrome'
		)

		WebUI.click(
			css(selector + ' button')
		)

		esperar(dgmm, naveId) { d ->

			d.envios.find {
				it.id == envioId1
			}.evidencias.any {
				it.evidenciaId == evidencia.evidenciaId &&
				it.decision == 'APROBADA'
			}
		}
	}

	def tresAprobadas = S.detalle(dgmm, naveId)

	assert tresAprobadas.envios[0].evidencias.count {
		it.decision == 'APROBADA'
	} == 3

	KeywordUtil.logInfo(
		'S10_14_03 APROBADO | ' +
		'Tres evidencias aprobadas desde Chrome.'
	)

	aprobados++

	// =================================================
	// 04 - DGMM OBSERVA EL CUARTO DOCUMENTO.
	// =================================================

	def observada = evidencias1[3]

	String selectorRevision =
		"form[data-pp='revision']" +
		"[data-eid='${observada.evidenciaId}']"

	WebUI.waitForElementVisible(
		css(selectorRevision), 15
	)

	WebUI.selectOptionByValue(
		css(selectorRevision + ' select[name="decision"]'),
		'OBSERVAR',
		false
	)

	WebUI.setText(
		css(selectorRevision + ' textarea[name="observacion"]'),
		'Se requiere una segunda version del PDF ficticio.'
	)

	WebUI.click(
		css(selectorRevision + ' button')
	)

	def conObservacion = esperar(dgmm, naveId) { d ->

		d.envios[0].evidencias.any {
			it.evidenciaId == observada.evidenciaId &&
			it.decision == 'OBSERVADA'
		}
	}

	assert conObservacion.envios[0].evidencias.count {
		it.decision == 'OBSERVADA'
	} == 1

	KeywordUtil.logInfo(
		'S10_14_04 APROBADO | ' +
		'Una evidencia observada desde Chrome.'
	)

	aprobados++

	// =================================================
	// 05 - DGMM DEVUELVE EL EXPEDIENTE.
	// =================================================

	WebUI.waitForElementVisible(
		css('form[data-pp="devolver"]'), 15
	)

	WebUI.setText(
		css('form[data-pp="devolver"] ' +
			'textarea[name="observacion"]'),
		'Devolver para corregir documento ficticio.'
	)

	WebUI.click(
		css('form[data-pp="devolver"] button')
	)

	def devuelto = esperar(dgmm, naveId) { d ->
		d.solicitud.estado == 'SUBSANACION'
	}

	assert devuelto.solicitud.ultimoEnvioId == envioId1

	assert devuelto.historial.any {
		it.accion == 'DEVOLVER'
	}

	KeywordUtil.logInfo(
		'S10_14_05 APROBADO | ' +
		'Expediente devuelto desde Chrome.'
	)

	aprobados++

	WebUI.closeBrowser()

	// =================================================
	// 06 - AGENTE VE EL DOCUMENTO OBSERVADO.
	// =================================================

	iniciarWeb('agente@navesitas.pa', naveId)

	def requisitoObservado = devuelto.requisitos.find {
		it.id == observada.requisitoId
	}

	assert requisitoObservado != null

	String selectorCarga =
		"form[data-pp='cargar']" +
		"[data-rid='${requisitoObservado.id}']"

	WebUI.waitForElementVisible(
		css(selectorCarga), 15
	)

	// Solo el requisito observado debe permitir
	// cargar una version nueva.
	def cargas = WebUI.findWebElements(
		css('form[data-pp="cargar"]'), 10
	)

	assert cargas.size() == 1 :
		'Deberia poder corregirse solo un documento.'

	KeywordUtil.logInfo(
		'S10_14_06 APROBADO | ' +
		'Agente visualiza un formulario de correccion.'
	)

	aprobados++

	// =================================================
	// 07 - AGENTE CARGA SEGUNDA VERSION.
	// =================================================

	File corregido = S.generarPdf(
		'Segunda version corregida desde Chrome'
	)

	temporales.add(corregido)

	WebUI.uploadFile(
		css(selectorCarga + ' input[name="archivo"]'),
		corregido.absolutePath
	)

	WebUI.click(
		css(selectorCarga + ' button')
	)

	def conCorreccion = esperar(agente, naveId) { d ->

		d.requisitos.any {
			it.id == requisitoObservado.id &&
			it.evidenciaId != observada.evidenciaId &&
			it.version == 2
		}
	}

	def requisitoCorregido = conCorreccion.requisitos.find {
		it.id == requisitoObservado.id
	}

	assert requisitoCorregido.hashSha256
		.equalsIgnoreCase(S.sha256(corregido))

	assert conCorreccion.envios[0].evidencias.any {
		it.evidenciaId == observada.evidenciaId &&
		it.decision == 'OBSERVADA'
	}

	KeywordUtil.logInfo(
		"S10_14_07 APROBADO | " +
		"Version 2=${requisitoCorregido.evidenciaId}"
	)

	aprobados++

	// =================================================
	// 08 - SEGUNDO ENVIO DESDE CHROME.
	// =================================================

	WebUI.waitForElementVisible(
		css('form[data-pp="enviar"] button'), 15
	)

	String deshabilitado = WebUI.getAttribute(
		css('form[data-pp="enviar"] button'),
		'disabled'
	)

	assert deshabilitado == null :
		'El boton de envio permanece deshabilitado.'

	WebUI.click(
		css('form[data-pp="enviar"] button')
	)

	def segundo = esperar(agente, naveId) { d ->
		d.solicitud.estado == 'EN_REVISION' &&
		d.envios.size() == 2
	}

	def envioId2 = segundo.solicitud.ultimoEnvioId

	assert envioId2 != envioId1

	def primerHistorico = segundo.envios.find {
		it.id == envioId1
	}

	def segundoHistorico = segundo.envios.find {
		it.id == envioId2
	}

	assert primerHistorico != null
	assert segundoHistorico != null

	assert segundoHistorico.evidencias.size() == 4

	assert segundoHistorico.evidencias.every {
		it.decision == null
	}

	assert segundoHistorico.evidencias.any {
		it.evidenciaId == requisitoCorregido.evidenciaId
	}

	assert primerHistorico.evidencias.any {
		it.evidenciaId == observada.evidenciaId &&
		it.decision == 'OBSERVADA'
	}

	KeywordUtil.logInfo(
		"S10_14_08 APROBADO | " +
		"Primer envio=${envioId1}, " +
		"segundo envio=${envioId2}"
	)

	aprobados++

	// =================================================
	// RESULTADO FINAL.
	// =================================================

	assert aprobados == 8

	KeywordUtil.markPassed(
		"S10_14 aprobado: ${aprobados}/8 escenarios. " +
		"Nave=${naveId}. " +
		"Se verificaron revisiones DGMM, observacion, " +
		"devolucion, correccion PDF y segundo envio " +
		"desde Chrome, conservando el historial."
	)

} finally {

	try {
		WebUI.closeBrowser()
	} catch (Exception ignorada) {
		// Navegador ya cerrado.
	}

	temporales.each { archivo ->
		if (archivo != null && archivo.exists()) {
			archivo.delete()
		}
	}
}