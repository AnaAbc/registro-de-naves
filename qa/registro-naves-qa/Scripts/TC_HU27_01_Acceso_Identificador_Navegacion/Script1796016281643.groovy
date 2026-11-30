
import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType
import com.kms.katalon.core.model.FailureHandling

String base = 'http://localhost:8080'

def css = { String selector ->
	TestObject objeto = new TestObject(selector)
	objeto.addProperty(
		'css',
		ConditionType.EQUALS,
		selector
	)
	return objeto
}

def comprobar = { boolean condicion, String mensaje ->
	assert condicion : mensaje
	println('[HU27-01] OK: ' + mensaje)
}

String id = naveId.toString().trim()

assert id ==~ /[1-9][0-9]*/ :
	'Debe indicar el ID de una nave válida.'

assert password?.trim() :
	'Debe configurar la contraseña del agente.'

WebUI.openBrowser('')
WebUI.maximizeWindow()

try {

	// ESCENARIO 1: Iniciar sesión como agente naviero
	WebUI.navigateToUrl(base + '/login.html')

	WebUI.waitForElementVisible(css('input[name="correo"]'), 15)

	WebUI.setText(
		css('input[name="correo"]'),
		correo
	)

	WebUI.setText(
		css('input[name="password"]'),
		password
	)

	WebUI.click(css('#form-login button[type="submit"]'))

	WebUI.waitForPageLoad(15)

	comprobar(
		!WebUI.getUrl().contains('login.html'),
		'Inicio de sesión completado'
	)

	// ESCENARIO 2: Abrir expediente de una nave propia
	String urlExpediente =
		base + '/expediente.html?naveId=' + id

	WebUI.navigateToUrl(urlExpediente)

	WebUI.waitForElementVisible(
		css('#abrir-pasaporte'),
		20
	)

	comprobar(
		WebUI.waitForElementVisible(
			css('#tarjeta-pasaporte'),
			15,
			FailureHandling.OPTIONAL
		),
		'Tarjeta Navecitas ID visible'
	)

	// ESCENARIO 3: Verificar enlace al pasaporte
	String enlace = WebUI.getAttribute(
		css('#abrir-pasaporte'),
		'href'
	)

	comprobar(
		enlace.contains('/pasaporte.html?naveId=' + id),
		'Enlace del pasaporte utiliza la nave correcta'
	)

	WebUI.click(css('#abrir-pasaporte'))

	WebUI.waitForElementVisible(
		css('#pp-id'),
		20
	)

	// ESCENARIO 4: Identificador NAV correcto
	String identificadorEsperado =
		'NAV-' + id.padLeft(6, '0')

	String identificadorObtenido =
		WebUI.getText(css('#pp-id')).trim()

	comprobar(
		identificadorObtenido == identificadorEsperado,
		'Identificador correcto: ' + identificadorEsperado
	)

	// ESCENARIO 5: Aviso académico
	String aviso = WebUI.getText(css('#pp-aviso'))

	comprobar(
		aviso.contains('Sin validez oficial'),
		'Aviso académico presente'
	)

	// ESCENARIO 6: Regresar al mismo expediente
	WebUI.click(css('#pp-volver'))

	WebUI.waitForPageLoad(15)

	String urlFinal = WebUI.getUrl()

	comprobar(
		urlFinal.contains('/expediente.html?naveId=' + id),
		'Regreso al expediente de la misma nave'
	)

	println('HU27-01: TODOS LOS ESCENARIOS APROBADOS')

} finally {
	WebUI.closeBrowser()
}
