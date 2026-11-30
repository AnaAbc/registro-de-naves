
import navesitas.Hu13

import com.kms.katalon.core.testcase.TestCaseFactory
import com.kms.katalon.core.keyword.BuiltinKeywords as TC
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS
import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType
import com.kms.katalon.core.model.FailureHandling
String base = 'http://localhost:8080'

String id = naveId.toString().trim()

assert id ==~ /[1-9][0-9]*/ :
	'Debe indicar el ID de una nave válida.'

String clave = System.getenv('NAVESITAS_CLAVE') ?: 'Navesitas2026*'

// =====================================================
// FUNCIONES AUXILIARES
// =====================================================

def css = { String selector ->
	TestObject obj = new TestObject(selector)
	obj.addProperty(
		'css',
		ConditionType.EQUALS,
		selector
	)
	return obj
}

def comprobar = { boolean condicion, String mensaje ->
	assert condicion : mensaje
	println('[HU27-02] OK: ' + mensaje)
}

// Espera a que la carga asíncrona del pasaporte finalice.

def esperarPasaporte = {

	boolean terminado = false

	for (int intento = 0; intento < 50; intento++) {

		def resultado = WebUI.executeJavaScript(
			'''
            const pasaporte = document.querySelector('#pasaporte');

            return pasaporte !== null &&
                   pasaporte.getAttribute('aria-busy') === 'false' &&
                   !document.querySelector('#pp-contenido')
                       .classList.contains('oculto');
            ''',
			null
		)

		if (resultado == true) {
			terminado = true
			break
		}

		WebUI.delay(0.5)
	}

	return terminado
}


// =====================================================
// PARTE 1: CREAR SEGUNDO AGENTE AUTOMÁTICAMENTE
// =====================================================

Map segundoAgente = TC.callTestCase(
	TestCaseFactory.findTestCase(
		'Test Cases/TC_AUX_Crear_Segundo_Agente'
	),
	[:],
	FailureHandling.STOP_ON_FAILURE
)

assert segundoAgente?.correo :
	'El auxiliar no devolvió el correo del segundo agente.'

assert segundoAgente?.cookie :
	'El auxiliar no devolvió una sesión válida.'

println('[HU27-02] Segundo agente creado: ' + segundoAgente.correo)

// =====================================================
// PARTE 2: AUTENTICACIÓN DE LOS CUATRO USUARIOS
// =====================================================

Map cuentas = [
	agente : 'agente@navesitas.pa',
	dgmm   : 'revisor@navesitas.pa',
	auditor: 'auditor@navesitas.pa',
	ajeno  : segundoAgente.correo
]

Map sesiones = [:]

cuentas.each { rol, correo ->

	sesiones[rol] = (rol == 'ajeno')
		? segundoAgente.cookie
		: Hu13.login(correo)

	comprobar(
		sesiones[rol] != null,
		'Autenticación correcta: ' + rol
	)
}

// =====================================================
// PARTE 3: VERIFICAR PERMISOS DE LAS API
// =====================================================

String rutaNave = '/api/naves/' + id

['agente', 'dgmm', 'auditor'].each { rol ->

	def respuesta = Hu13.pedir(
		sesiones[rol],
		rutaNave
	)

	WS.verifyResponseStatusCode(respuesta, 200)

	comprobar(
		respuesta.getStatusCode() == 200,
		'Acceso autorizado a la nave: ' + rol
	)
}

// El segundo agente no puede consultar una nave ajena.
def respuestaAjeno = Hu13.pedir(
	sesiones.ajeno,
	rutaNave
)

comprobar(
	respuestaAjeno.getStatusCode() == 403,
	'Agente ajeno recibe HTTP 403'
)

// =====================================================
// PARTE 4: VERIFICAR PRIVACIDAD EN LA INTERFAZ WEB
// =====================================================

def revisarWeb = { String rol, String correo, boolean verPersonas ->

	WebUI.openBrowser('')

	try {
		WebUI.navigateToUrl(base + '/login.html')

		WebUI.waitForElementVisible(
			css('input[name="correo"]'),
			15
		)

		WebUI.setText(
			css('input[name="correo"]'),
			correo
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
			!WebUI.getUrl().contains('login.html'),
			'Sesión web iniciada: ' + rol
		)

		WebUI.navigateToUrl(
			base + '/pasaporte.html?naveId=' + id
		)

		comprobar(
			esperarPasaporte(),
			'Carga del pasaporte completada: ' + rol
		)

		comprobar(
			WebUI.verifyElementVisible(
				css('#pp-contenido'),
				FailureHandling.OPTIONAL
			),
			'Contenido del pasaporte visible: ' + rol
		)

		comprobar(
			WebUI.getText(css('#pp-titulo'))
				.contains('Pasaporte digital'),
			'Título del pasaporte correcto: ' + rol
		)

		boolean personasVisibles = Boolean.valueOf(
			WebUI.executeJavaScript(
				'''
        const seccion = document.querySelector(
            '#pp-seccion-propietarios'
        );

        return seccion !== null &&
               !seccion.hidden &&
               getComputedStyle(seccion).display !== 'none';
        ''',
				null
			).toString()
		)
		
		comprobar(
			personasVisibles == verPersonas,
			'Privacidad de propietarios correcta: ' + rol
		)

		// DGMM y auditor no deben tener controles de edición.
		if (rol in ['dgmm', 'auditor']) {

			boolean hayCamposEditables = Boolean.valueOf(
				WebUI.executeJavaScript(
					'''
        return document.querySelector(
            '#pasaporte input:not([readonly]):not([disabled]), ' +
            '#pasaporte textarea:not([readonly]):not([disabled]), ' +
            '#pasaporte [contenteditable="true"]'
        ) !== null;
        ''',
					null
				).toString()
			)

			comprobar(
				!hayCamposEditables,
				'Pasaporte sin campos editables: ' + rol
			)
		}

	} finally {
		WebUI.closeBrowser()
	}
}

// Agente dueño: puede ver propietario y agente residente.
revisarWeb('agente', cuentas.agente, true)

// DGMM: consulta el pasaporte sin información privada.
revisarWeb('dgmm', cuentas.dgmm, false)

// Auditor: consulta sin información privada ni edición.
revisarWeb('auditor', cuentas.auditor, false)

// =====================================================
// RESULTADO FINAL
// =====================================================

println('==========================================')
println('HU27-02: PERMISOS Y PRIVACIDAD APROBADOS')
println('==========================================')
