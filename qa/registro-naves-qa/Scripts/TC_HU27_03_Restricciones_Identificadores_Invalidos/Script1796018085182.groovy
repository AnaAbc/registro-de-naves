

import navesitas.Hu13

import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType
import com.kms.katalon.core.model.FailureHandling

// =====================================================
// HU27_03 - RESTRICCIONES E IDENTIFICADORES INVALIDOS
// =====================================================

String base = 'http://localhost:8080'

String clave = System.getenv('NAVESITAS_CLAVE') ?: 'Navesitas2026*'

assert correoAdmin?.trim() :
	'Debe configurar el correo del administrador.'

assert correoAgente?.trim() :
	'Debe configurar el correo del agente.'

// =====================================================
// FUNCIONES AUXILIARES
// =====================================================

def css = { String selector ->

	TestObject obj = new TestObject(selector)
	obj.addProperty('css', ConditionType.EQUALS, selector)

	return obj
}

def comprobar = { boolean condicion, String mensaje ->

	assert condicion : mensaje

	println('[HU27-03] OK: ' + mensaje)
}

// Esperar a que aparezca un mensaje en la pagina.
def esperarMensaje = { String esperado ->

	boolean encontrado = false

	for (int intento = 0; intento < 50; intento++) {

		boolean aparece = WebUI.executeJavaScript(
			'''
            return document.body !== null &&
                   document.body.innerText.includes(arguments[0]);
            ''',
			[esperado]
		) == true

		if (aparece) {
			encontrado = true
			break
		}

		WebUI.delay(0.25)
	}

	return encontrado
}

// Comprobar si los datos del pasaporte son visibles.
def contenidoVisible = {

	return WebUI.executeJavaScript(
		'''
        const contenido = document.querySelector('#pp-contenido');

        if (!contenido || contenido.hidden) {
            return false;
        }

        const estilo = getComputedStyle(contenido);

        return contenido.getClientRects().length > 0 &&
               estilo.display !== 'none' &&
               estilo.visibility !== 'hidden';
        ''',
		null
	) == true
}

// =====================================================
// EJECUCION
// =====================================================

WebUI.openBrowser('')

try {

	WebUI.maximizeWindow()

	// ================================================
	// ESCENARIO 1: USUARIO ANONIMO
	// ================================================

	println('HU27-03: Escenario 1 - Usuario anonimo')

	WebUI.navigateToUrl(
		base + '/pasaporte.html?naveId=1'
	)

	WebUI.waitForPageLoad(15)

	comprobar(
		WebUI.getUrl().contains('/login.html'),
		'Usuario anonimo redirigido al login'
	)

	// ================================================
	// ESCENARIO 2: ADMINISTRADOR
	// ================================================

	println('HU27-03: Escenario 2 - Administrador')

	// Usa el mismo helper y contraseña que los demas roles.
	String sesionAdmin = Hu13.login(correoAdmin.trim())

	comprobar(
		sesionAdmin != null,
		'Administrador autenticado correctamente'
	)

	def respuestaAdmin = Hu13.pedir(
		sesionAdmin,
		'/pasaporte.html?naveId=1'
	)

	WS.verifyResponseStatusCode(respuestaAdmin, 403)

	comprobar(
		respuestaAdmin.getStatusCode() == 403,
		'Administrador recibe HTTP 403'
	)

	// ================================================
	// ESCENARIO 3: AUTENTICAR AL AGENTE EN CHROME
	// ================================================

	println('HU27-03: Escenario 3 - Agente autorizado')

	WebUI.navigateToUrl(base + '/login.html')

	WebUI.waitForElementVisible(
		css('input[name="correo"]'),
		15
	)

	WebUI.setText(
		css('input[name="correo"]'),
		correoAgente.trim()
	)

	WebUI.setText(
		css('input[name="password"]'),
		clave
	)

	WebUI.click(
		css('#form-login button[type="submit"]')
	)

	WebUI.waitForPageLoad(15)

	comprobar(
		!WebUI.getUrl().contains('/login.html'),
		'Inicio de sesion del agente completado'
	)

	// ================================================
	// ESCENARIO 4: IDENTIFICADORES INVALIDOS
	// ================================================

	println('HU27-03: Escenario 4 - IDs invalidos')

	List<String> idsInvalidos = ['abc', '0', '-1']

	idsInvalidos.each { String idInvalido ->

		WebUI.navigateToUrl(
			base + '/pasaporte.html?naveId=' + idInvalido
		)

		comprobar(
			esperarMensaje('El enlace no indica una nave válida.'),
			'ID invalido rechazado: ' + idInvalido
		)

		comprobar(
			!contenidoVisible(),
			'Contenido de nave oculto: ' + idInvalido
		)

		// No deben realizarse consultas de datos de naves.
		boolean consultoNaves = WebUI.executeJavaScript(
			'''
            return performance.getEntriesByType('resource')
                .some(recurso => {
                    const ruta = new URL(recurso.name).pathname;
                    return ruta.startsWith('/api/naves/');
                });
            ''',
			null
		) == true

		comprobar(
			!consultoNaves,
			'Sin consultas API de naves: ' + idInvalido
		)
	}

	// ================================================
	// ESCENARIO 5: NAVE INEXISTENTE
	// ================================================

	println('HU27-03: Escenario 5 - Nave inexistente')

	String idInexistente = '99999999'

	// Comprobar antes que realmente no exista.
	String sesionAgente = Hu13.login(correoAgente.trim())

	def respuestaInexistente = Hu13.pedir(
		sesionAgente,
		'/api/naves/' + idInexistente
	)

	WS.verifyResponseStatusCode(respuestaInexistente, 404)

	WebUI.navigateToUrl(
		base + '/pasaporte.html?naveId=' + idInexistente
	)

	comprobar(
		esperarMensaje('No se encontró la nave indicada.'),
		'Nave inexistente rechazada correctamente'
	)

	comprobar(
		!contenidoVisible(),
		'No se muestran datos de una nave inexistente'
	)

	// ================================================
	// RESULTADO FINAL
	// ================================================

	println('==========================================')
	println('HU27-03: TODOS LOS ESCENARIOS APROBADOS')
	println('==========================================')

} finally {

	WebUI.closeBrowser()
}
