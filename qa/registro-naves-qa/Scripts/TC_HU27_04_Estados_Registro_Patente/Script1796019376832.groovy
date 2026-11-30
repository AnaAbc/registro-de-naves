
import navesitas.Hu13

import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType
import com.kms.katalon.core.model.FailureHandling

// =====================================================
// HU27_04 - ESTADOS DEL REGISTRO Y PATENTE
// =====================================================

String base = 'http://localhost:8080'
String correo = 'agente@navesitas.pa'
String clave = System.getenv('NAVESITAS_CLAVE') ?: 'Navesitas2026*'

String id = naveId.toString().trim()

assert id ==~ /[1-9][0-9]*/ :
	'Debe indicar una nave válida.'

def css = { String selector ->
	TestObject obj = new TestObject(selector)
	obj.addProperty('css', ConditionType.EQUALS, selector)
	return obj
}

def comprobar = { boolean condicion, String mensaje ->
	assert condicion : mensaje
	println('[HU27-04] OK: ' + mensaje)
}

// =====================================================
// PARTE 1: OBTENER DATOS REALES DE LA NAVE
// =====================================================

String sesion = Hu13.login(correo)
assert sesion : 'No se pudo autenticar el agente.'

def respuestaNave = Hu13.pedir(
	sesion,
	'/api/naves/' + id
)

comprobar(
	respuestaNave.getStatusCode() == 200,
	'Nave consultada correctamente'
)

Map datosNave = Hu13.json(respuestaNave) as Map

def respuestaTramite = Hu13.pedir(
	sesion,
	'/api/naves/' + id + '/tramite'
)

String estadoTramite = datosNave.estadoTramite?.toString()

if (respuestaTramite.getStatusCode() == 200) {
	Map datosTramite = Hu13.json(respuestaTramite) as Map
	if (datosTramite.estado != null) {
		estadoTramite = datosTramite.estado.toString()
	}
}

def respuestaPatente = Hu13.pedir(
	sesion,
	'/api/naves/' + id + '/patente-provisional'
)

Map datosPatente = null

if (respuestaPatente.getStatusCode() == 200) {
	datosPatente = Hu13.json(respuestaPatente) as Map
}

println('[HU27-04] Estado trámite: ' + estadoTramite)
println('[HU27-04] Estado nave: ' + datosNave.estado)
println('[HU27-04] HTTP patente: ' + respuestaPatente.getStatusCode())

// =====================================================
// PARTE 2: INICIAR SESIÓN WEB
// =====================================================

WebUI.openBrowser('')

try {
	WebUI.maximizeWindow()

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
		!WebUI.getUrl().contains('/login.html'),
		'Inicio de sesión web completado'
	)

	// =================================================
	// PARTE 3: ABRIR EL PASAPORTE
	// =================================================

	WebUI.navigateToUrl(
		base + '/pasaporte.html?naveId=' + id
	)

	boolean terminado = false

	for (int intento = 0; intento < 50; intento++) {

		def resultado = WebUI.executeJavaScript(
			'''
            const p = document.querySelector('#pasaporte');
            const c = document.querySelector('#pp-contenido');

            return p !== null &&
                   c !== null &&
                   p.getAttribute('aria-busy') === 'false' &&
                   !c.classList.contains('oculto');
            ''',
			null
		)

		if (resultado == true) {
			terminado = true
			break
		}

		WebUI.delay(0.5)
	}

	comprobar(
		terminado,
		'Pasaporte cargado correctamente'
	)

	// =================================================
	// ESCENARIO 1: REGISTRO BASADO EN EL TRÁMITE
	// =================================================

	String etiquetaRegistro = WebUI.executeJavaScript(
		'''
        return ppEstadoRegistro(arguments[0]).texto;
        ''',
		[estadoTramite]
	).toString()

	String registroVisible = WebUI.getText(
		css('#pp-registro-estado')
	).trim()

	comprobar(
		registroVisible.contains(etiquetaRegistro),
		'Estado del registro coincide con el trámite'
	)

	String notaRegistro = WebUI.getText(
		css('#pp-registro-nota')
	)

	comprobar(
		notaRegistro.contains('Estado de la nave:'),
		'Estado de la nave se presenta por separado'
	)

	println('[HU27-04] Registro visible: ' + registroVisible)

	// =================================================
	// ESCENARIO 2: ESTADO REAL DE LA PATENTE
	// =================================================

	String estadoPatenteVisible = WebUI.getText(
		css('#pp-patente-estado')
	).trim()

	String notaPatenteVisible = WebUI.getText(
		css('#pp-patente-nota')
	).trim()

	String estadoPatenteEsperado = WebUI.executeJavaScript(
		'''
        return ppEstadoPatente(arguments[0]).texto;
        ''',
		[datosPatente]
	).toString()

	comprobar(
		estadoPatenteVisible.contains(estadoPatenteEsperado),
		'Estado real de la patente coincide con la regla'
	)

	println('[HU27-04] Patente visible: ' + estadoPatenteVisible)

	if (estadoPatenteEsperado == 'Emitida') {
		comprobar(
			notaPatenteVisible.contains('Número'),
			'La patente emitida muestra su número'
		)
	}

	// =================================================
	// PARTE 4: PRUEBAS DE ESTADOS SIN MODIFICAR BD
	// =================================================

	// Estos casos ejecutan la función REAL ppEstadoPatente()
	// cargada desde pasaporte.js, con datos de prueba.

	List<Map> escenarios = [

		[
			nombre: 'Sin solicitud habilitada',
			datos: [
				habilitada: true,
				solicitud: null
			],
			esperado: 'Sin solicitud'
		],

		[
			nombre: 'Patente no habilitada',
			datos: [
				habilitada: false,
				motivo: 'No cumple las condiciones',
				solicitud: null
			],
			esperado: 'No habilitada'
		],

		[
			nombre: 'Solicitud en borrador',
			datos: [
				habilitada: true,
				solicitud: [estado: 'BORRADOR']
			],
			esperado: 'En preparación'
		],

		[
			nombre: 'Solicitud en revisión',
			datos: [
				habilitada: true,
				solicitud: [estado: 'EN_REVISION']
			],
			esperado: 'En revisión'
		],

		[
			nombre: 'Solicitud en subsanación',
			datos: [
				habilitada: true,
				solicitud: [estado: 'SUBSANACION']
			],
			esperado: 'Requiere subsanación'
		],

		[
			nombre: 'Aprobada sin emisión',
			datos: [
				habilitada: true,
				solicitud: [estado: 'APROBADA'],
				emision: null
			],
			esperado: 'Aprobada'
		],

		[
			nombre: 'Aprobada con emisión',
			datos: [
				habilitada: true,
				solicitud: [estado: 'APROBADA'],
				emision: [
					numero: 'PP-QA-0001',
					fecha: '2026-11-30'
				]
			],
			esperado: 'Emitida'
		],

		[
			nombre: 'Error de consulta',
			datos: null,
			esperado: 'No disponible'
		]
	]

	escenarios.each { Map escenario ->

		def resultado = WebUI.executeJavaScript(
			'''
            return ppEstadoPatente(arguments[0]);
            ''',
			[escenario.datos]
		)

		comprobar(
			resultado.texto == escenario.esperado,
			escenario.nombre + ' -> ' + escenario.esperado
		)

		if (escenario.nombre == 'Patente no habilitada') {
			comprobar(
				resultado.nota.contains('No cumple las condiciones'),
				'Patente no habilitada muestra motivo'
			)
		}

		if (escenario.nombre == 'Aprobada sin emisión') {
			comprobar(
				resultado.texto != 'Emitida',
				'Aprobada sin emisión no figura como Emitida'
			)
		}

		if (escenario.nombre == 'Aprobada con emisión') {
			comprobar(
				resultado.nota.contains('PP-QA-0001'),
				'Patente emitida presenta número'
			)

			comprobar(
				resultado.nota.contains('2026'),
				'Patente emitida presenta fecha'
			)
		}
	}

	// =================================================
	// RESULTADO FINAL
	// =================================================

	println('==========================================')
	println('HU27-04: ESTADOS VERIFICADOS CORRECTAMENTE')
	println('==========================================')

} finally {
	WebUI.closeBrowser()
}
