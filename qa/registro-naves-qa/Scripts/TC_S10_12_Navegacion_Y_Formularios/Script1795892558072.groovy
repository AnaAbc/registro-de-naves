import navesitas.Hu13 as H
import navesitas.Sprint10 as S

import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType
import com.kms.katalon.core.util.KeywordUtil

// =====================================================
// S10_12 - NAVEGACION Y FORMULARIOS WEB
// 8 escenarios agrupados.
// =====================================================

String BASE = 'http://localhost:8080'

String correo = 'agente@navesitas.pa'
String clave = System.getenv('NAVESITAS_CLAVE') ?:
	'Navesitas2026*'

String agente = H.login(correo)
String dgmm = H.login('revisor@navesitas.pa')

assert agente != null
assert dgmm != null

int aprobados = 0

// Crear selectores CSS sin Object Repository.
def css = { String selector ->

	TestObject objeto = new TestObject(selector)

	objeto.addProperty(
		'css',
		ConditionType.EQUALS,
		selector
	)

	return objeto
}

try {

	// =================================================
	// 01 - PREPARAR NAVE APROBADA.
	// =================================================

	def naveId = S.prepararNaveAprobada(
		agente, dgmm
	)

	def inicial = S.detalle(agente, naveId)

	assert inicial.habilitada == true
	assert inicial.solicitud == null

	KeywordUtil.logInfo(
		"S10_12_01 APROBADO | Nave=${naveId} preparada."
	)

	aprobados++

	// =================================================
	// 02 - INICIAR SESION DESDE EL NAVEGADOR.
	// =================================================

	WebUI.openBrowser('')

	WebUI.maximizeWindow()

	WebUI.navigateToUrl(BASE + '/login.html')

	WebUI.waitForElementVisible(
		css('#form-login'), 15
	)

	WebUI.setText(
		css('#correo'),
		correo
	)

	WebUI.setText(
		css('#password'),
		clave
	)

	WebUI.click(
		css('#btn-entrar')
	)

	WebUI.waitForPageLoad(15)

	// La sesion se verificara al cargar
	// la pagina protegida de patentes.
	WebUI.navigateToUrl(
		BASE + '/patentes.html'
	)

	WebUI.waitForElementVisible(
		css('#filtro-patente'), 15
	)

	WebUI.waitForElementPresent(
		css('#lista-patentes'), 15
	)

	assert !WebUI.getUrl().contains('/login.html') :
		'La sesion web no se establecio.'

	KeywordUtil.logInfo(
		'S10_12_02 APROBADO | Sesion web iniciada.'
	)

	aprobados++

	// =================================================
	// 03 - CONSULTAR LISTADO DE PATENTES.
	// =================================================

	WebUI.verifyElementPresent(
		css('#filtro-patente'), 10
	)

	WebUI.verifyElementPresent(
		css('#lista-patentes'), 10
	)

	WebUI.verifyElementPresent(
		css('#iniciar-patente'), 10
	)

	KeywordUtil.logInfo(
		'S10_12_03 APROBADO | Listado y controles presentes.'
	)

	aprobados++

	// =================================================
	// 04 - COMPROBAR FILTROS DEL LISTADO.
	// =================================================

	[
		'BORRADOR',
		'EN_REVISION',
		'SUBSANACION',
		'APROBADA'
	].each { estado ->

		WebUI.selectOptionByValue(
			css('#filtro-patente'),
			estado,
			false
		)

		assert WebUI.getAttribute(
			css('#filtro-patente'),
			'value'
		) == estado :
			"No se selecciono el filtro ${estado}"
	}

	// Dejar filtro en Todos.
	WebUI.selectOptionByValue(
		css('#filtro-patente'),
		'',
		false
	)

	KeywordUtil.logInfo(
		'S10_12_04 APROBADO | Filtros seleccionables.'
	)

	aprobados++

	// =================================================
	// 05 - SELECCIONAR NAVE Y ABRIR PATENTE.
	// =================================================

	WebUI.waitForElementVisible(
		css('#form-iniciar'), 15
	)

	// El selector es dinamico y se llena
	// con las naves elegibles del agente.
	String opcionNave =
		"#nave-elegida option[value='${naveId}']"

	WebUI.waitForElementPresent(
		css(opcionNave), 15
	)

	WebUI.selectOptionByValue(
		css('#nave-elegida'),
		naveId.toString(),
		false
	)

	WebUI.click(
		css('#form-iniciar button')
	)

	WebUI.waitForPageLoad(15)

	assert WebUI.getUrl().contains(
		'/patente-provisional.html'
	)

	assert WebUI.getUrl().contains(
		"naveId=${naveId}"
	)

	WebUI.waitForElementVisible(
		css('#contenido-patente'), 15
	)

	// Esperar el formulario creado por JS.
	WebUI.waitForElementVisible(
		css('form[data-pp="crear"]'), 15
	)

	KeywordUtil.logInfo(
		'S10_12_05 APROBADO | ' +
		'Nave seleccionada y formulario abierto.'
	)

	aprobados++

	// =================================================
	// 06 - CREAR BORRADOR DESDE LA INTERFAZ.
	// =================================================

	WebUI.selectOptionByValue(
		css('form[data-pp="crear"] select[name="procedencia"]'),
		'CONSTRUCCION',
		false
	)

	WebUI.click(
		css('form[data-pp="crear"] button')
	)

	// El formulario de creacion desaparece cuando
	// la solicitud ya existe y aparecen los
	// formularios de carga documental.
	WebUI.waitForElementPresent(
		css('form[data-pp="cargar"]'), 15
	)

	def creada = S.detalle(agente, naveId)

	assert creada.solicitud != null
	assert creada.solicitud.estado == 'BORRADOR'
	assert creada.solicitud.procedencia == 'CONSTRUCCION'

	def solicitudId = creada.solicitud.id

	KeywordUtil.logInfo(
		"S10_12_06 APROBADO | " +
		"Borrador creado desde Web UI. ID=${solicitudId}"
	)

	aprobados++

	// =================================================
	// 07 - VERIFICAR FORMULARIOS DOCUMENTALES.
	// =================================================

	def formularios = WebUI.findWebElements(
		css('form[data-pp="cargar"]'), 10
	)

	assert formularios.size() == 4 :
		'Se esperaban cuatro formularios de PDF base.'

	def archivos = WebUI.findWebElements(
		css('form[data-pp="cargar"] input[type="file"]'),
		10
	)

	assert archivos.size() == 4

	assert creada.requisitos.size() == 4

	WebUI.verifyElementNotPresent(
		css('form[data-pp="confirmar"]'), 3
	)

	KeywordUtil.logInfo(
		'S10_12_07 APROBADO | ' +
		'Cuatro formularios PDF y permisos correctos.'
	)

	aprobados++

	// =================================================
	// 08 - ENVIO BLOQUEADO Y PERSISTENCIA.
	// =================================================

	WebUI.waitForElementPresent(
		css('form[data-pp="enviar"] button'), 10
	)

	String deshabilitado = WebUI.getAttribute(
		css('form[data-pp="enviar"] button'),
		'disabled'
	)

	assert deshabilitado != null :
		'El boton de envio deberia estar deshabilitado.'

	def antes = S.detalle(agente, naveId)

	assert antes.solicitud.requisitosConfirmados == false
	assert antes.envios.isEmpty()

	// Recargar la pagina.
	WebUI.refresh()

	WebUI.waitForElementPresent(
		css('form[data-pp="cargar"]'), 15
	)

	def despues = S.detalle(agente, naveId)

	assert despues.solicitud.id == solicitudId
	assert despues.solicitud.estado == 'BORRADOR'
	assert despues.requisitos.size() == 4

	KeywordUtil.logInfo(
		'S10_12_08 APROBADO | ' +
		'Envio bloqueado y borrador persistente.'
	)

	aprobados++

	// =================================================
	// RESULTADO FINAL.
	// =================================================

	assert aprobados == 8

	KeywordUtil.markPassed(
		"S10_12 aprobado: ${aprobados}/8 escenarios. " +
		"Nave=${naveId}, solicitud=${solicitudId}. " +
		"Se verificaron inicio de sesion web, " +
		"navegacion, filtros, creacion de borrador, " +
		"formularios documentales y persistencia."
	)

} finally {

	WebUI.closeBrowser()
}