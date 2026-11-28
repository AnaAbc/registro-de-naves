import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType
import com.kms.katalon.core.util.KeywordUtil

import java.nio.file.Files
import java.security.MessageDigest
import java.util.Arrays

// =====================================================
// S10_15 - EMISION DESDE INTERFAZ WEB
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
List<File> temporales = []

def css = { String selector ->
	TestObject objeto = new TestObject(selector)
	objeto.addProperty(
		'css', ConditionType.EQUALS, selector
	)
	return objeto
}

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
		'No se completo el cambio esperado.'
}

def descargar = { String cookie, def naveId ->

	def respuesta = S.descargarPatente(
		cookie, naveId
	)

	WS.verifyResponseStatusCode(respuesta, 200)

	File archivo = File.createTempFile(
		's10-emision-web-', '.pdf'
	)

	temporales.add(archivo)

	respuesta.writeResponseBodyToFile(
		archivo.absolutePath
	)

	byte[] bytes = Files.readAllBytes(
		archivo.toPath()
	)

	assert bytes.length > 100

	String hash = MessageDigest
		.getInstance('SHA-256')
		.digest(bytes)
		.encodeHex()
		.toString()

	String hashCabecera = respuesta.getHeaderField(
		'X-Content-SHA256'
	)

	assert hashCabecera?.equalsIgnoreCase(hash)

	return [
		bytes: bytes,
		hash: hash
	]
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

	def confirmar = S.confirmar(
		dgmm,
		naveId,
		true,
		'No se necesitan certificados tecnicos ' +
		'adicionales en este expediente ficticio.'
	)

	WS.verifyResponseStatusCode(confirmar, 200)

	def borrador = S.detalle(agente, naveId)

	assert borrador.requisitos.size() == 4

	borrador.requisitos.each { requisito ->

		File archivo = S.generarPdf(
			"Evidencia ficticia web - ${requisito.codigo}"
		)

		temporales.add(archivo)

		def carga = S.cargarPdf(
			agente, naveId, requisito.id, archivo
		)

		WS.verifyResponseStatusCode(carga, 200)
	}

	def envio = S.enviar(agente, naveId)

	WS.verifyResponseStatusCode(envio, 200)

	def enviado = H.json(envio)

	assert enviado.solicitud.estado == 'EN_REVISION'
	assert enviado.envios.size() == 1

	def envioId = enviado.solicitud.ultimoEnvioId

	def evidencias = enviado.envios[0].evidencias

	assert evidencias.size() == 4

	KeywordUtil.logInfo(
		"S10_15_01 APROBADO | Nave=${naveId}"
	)

	aprobados++

	// =================================================
	// 02 - DGMM ABRE REVISION WEB.
	// =================================================

	iniciarWeb('revisor@navesitas.pa', naveId)

	WebUI.waitForElementVisible(
		css('form[data-pp="revision"]'), 15
	)

	def formularios = WebUI.findWebElements(
		css('form[data-pp="revision"]'), 10
	)

	assert formularios.size() == 4

	WebUI.verifyElementPresent(
		css('form[data-pp="aprobar"]'), 10
	)

	KeywordUtil.logInfo(
		'S10_15_02 APROBADO | ' +
		'DGMM visualiza la revision y emision.'
	)

	aprobados++

	// =================================================
	// 03 - APROBAR CUATRO PDF DESDE CHROME.
	// =================================================

	evidencias.each { evidencia ->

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

			d.envios[0].evidencias.any {
				it.evidenciaId == evidencia.evidenciaId &&
				it.decision == 'APROBADA'
			}
		}
	}

	def revisado = S.detalle(dgmm, naveId)

	assert revisado.envios[0].evidencias.every {
		it.decision == 'APROBADA'
	}

	KeywordUtil.logInfo(
		'S10_15_03 APROBADO | Cuatro PDF aprobados.'
	)

	aprobados++

	// =================================================
	// 04 - EMITIR PATENTE DESDE CHROME.
	// =================================================

	WebUI.waitForElementVisible(
		css('form[data-pp="aprobar"] button'), 15
	)

	WebUI.click(
		css('form[data-pp="aprobar"] button')
	)

	def emitido = esperar(dgmm, naveId) { d ->
		d.solicitud.estado == 'APROBADA' &&
		d.emision != null
	}

	String numero = emitido.emision.numero

	assert numero?.startsWith('SIM-PP-')

	KeywordUtil.logInfo(
		"S10_15_04 APROBADO | Patente=${numero}"
	)

	aprobados++

	// =================================================
	// 05 - VERIFICAR EMISION E HISTORIAL.
	// =================================================

	assert emitido.solicitud.estado == 'APROBADA'
	assert emitido.emision.numero == numero

	assert emitido.historial.count {
		it.accion == 'APROBAR_EMITIR'
	} == 1

	assert emitido.envios.size() == 1

	assert emitido.envios[0].evidencias.every {
		it.decision == 'APROBADA'
	}

	KeywordUtil.logInfo(
		'S10_15_05 APROBADO | ' +
		'Emision unica e historial correcto.'
	)

	aprobados++

	WebUI.closeBrowser()

	// =================================================
	// 06 - AGENTE VISUALIZA PATENTE EMITIDA.
	// =================================================

	iniciarWeb('agente@navesitas.pa', naveId)

	WebUI.waitForElementPresent(
		css('a[href$="/patente-provisional/archivo"]'),
		15
	)

	WebUI.verifyElementNotPresent(
		css('form[data-pp="cargar"]'), 3
	)

	WebUI.verifyElementNotPresent(
		css('form[data-pp="enviar"]'), 3
	)

	def detalleAgente = S.detalle(agente, naveId)

	assert detalleAgente.emision.numero == numero

	KeywordUtil.logInfo(
		'S10_15_06 APROBADO | ' +
		'Agente visualiza la descarga de su patente.'
	)

	aprobados++

	WebUI.closeBrowser()

	// =================================================
	// 07 - AUDITOR VISUALIZA PATENTE SIN EDITAR.
	// =================================================

	iniciarWeb('auditor@navesitas.pa', naveId)

	WebUI.waitForElementPresent(
		css('a[href$="/patente-provisional/archivo"]'),
		15
	)

	[
		'form[data-pp="cargar"]',
		'form[data-pp="revision"]',
		'form[data-pp="aprobar"]',
		'form[data-pp="requisito"]',
		'form[data-pp="confirmar"]'
	].each { selector ->

		WebUI.verifyElementNotPresent(
			css(selector), 3
		)
	}

	def detalleAuditor = S.detalle(auditor, naveId)

	assert detalleAuditor.emision.numero == numero

	KeywordUtil.logInfo(
		'S10_15_07 APROBADO | ' +
		'Auditor visualiza patente sin editar.'
	)

	aprobados++

	// =================================================
	// 08 - VERIFICAR DESCARGAS Y SHA-256.
	// =================================================

	def pdfAgente = descargar(agente, naveId)
	def pdfDGMM = descargar(dgmm, naveId)
	def pdfAuditor = descargar(auditor, naveId)

	assert Arrays.equals(
		pdfAgente.bytes,
		pdfDGMM.bytes
	)

	assert Arrays.equals(
		pdfAgente.bytes,
		pdfAuditor.bytes
	)

	def finalDetalle = S.detalle(dgmm, naveId)

	assert finalDetalle.emision.hashSha256
		.equalsIgnoreCase(pdfAgente.hash)

	assert finalDetalle.solicitud.estado == 'APROBADA'

	KeywordUtil.logInfo(
		"S10_15_08 APROBADO | SHA256=${pdfAgente.hash}"
	)

	aprobados++

	// =================================================
	// RESULTADO GENERAL.
	// =================================================

	assert aprobados == 8

	KeywordUtil.markPassed(
		"S10_15 aprobado: ${aprobados}/8 escenarios. " +
		"Nave=${naveId}, patente=${numero}. " +
		"Se verificaron revision y emision web, " +
		"acceso de agente y auditor, " +
		"descargas identicas y SHA-256."
	)

} finally {

	try {
		WebUI.closeBrowser()
	} catch (Exception ignorada) {
	}

	temporales.each { archivo ->
		if (archivo != null && archivo.exists()) {
			archivo.delete()
		}
	}
}