
import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType

// =====================================================
// HU27_06 - FALLOS PARCIALES Y ACTUALIZACION
// =====================================================

String base = 'http://localhost:8080'
String correo = 'agente@navesitas.pa'
String clave = System.getenv('NAVESITAS_CLAVE') ?: 'Navesitas2026*'

String id = naveId.toString().trim()

assert id ==~ /[1-9][0-9]*/ :
	'Debe configurar el ID de una nave valida.'

def css = { String selector ->
	TestObject obj = new TestObject(selector)
	obj.addProperty('css', ConditionType.EQUALS, selector)
	return obj
}

def comprobar = { boolean condicion, String mensaje ->
	assert condicion : mensaje
	println('[HU27-06] OK: ' + mensaje)
}

// Esperar hasta que la pagina termine de cargar.
def esperarCarga = {

	boolean listo = false

	for (int i = 0; i < 60; i++) {

		boolean cargado = WebUI.executeJavaScript(
			'''
            const p = document.querySelector('#pasaporte');
            const c = document.querySelector('#pp-contenido');

            return p !== null &&
                   c !== null &&
                   p.getAttribute('aria-busy') === 'false' &&
                   !c.classList.contains('oculto');
            ''',
			null
		) == true

		if (cargado) {
			listo = true
			break
		}

		WebUI.delay(0.25)
	}

	return listo
}

// Esperar una ejecucion manual de cargarPasaporte().
def esperarRecarga = {

	boolean terminado = false

	for (int i = 0; i < 80; i++) {

		boolean listo = WebUI.executeJavaScript(
			'''
            return window.__hu27Done === true;
            ''',
			null
		) == true

		if (listo) {
			terminado = true
			break
		}

		WebUI.delay(0.25)
	}

	comprobar(
		terminado,
		'La recarga finalizo dentro del tiempo permitido'
	)

	String error = WebUI.executeJavaScript(
		'''
        return window.__hu27Error || '';
        ''',
		null
	).toString()

	comprobar(
		error.isEmpty(),
		'La recarga no produjo excepciones JavaScript'
	)

	comprobar(
		esperarCarga(),
		'Contenido visible despues de la recarga'
	)
}

// Ejecutar cargarPasaporte() y registrar cuando termina.
def recargar = {

	WebUI.executeJavaScript(
		'''
        window.__hu27Done = false;
        window.__hu27Error = '';

        Promise.resolve(cargarPasaporte())
            .then(() => {
                window.__hu27Done = true;
            })
            .catch(error => {
                window.__hu27Error = String(error);
                window.__hu27Done = true;
            });
        ''',
		null
	)

	esperarRecarga()
}

// Obtener contenido de una seccion.
def texto = { String selector ->

	return WebUI.executeJavaScript(
		'''
        const elemento = document.querySelector(arguments[0]);
        return elemento ? elemento.innerText.trim() : '';
        ''',
		[selector]
	).toString()
}

// =====================================================
// PARTE 1 - LOGIN Y PASAPORTE REAL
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
		'Sesion del agente iniciada'
	)

	WebUI.navigateToUrl(
		base + '/pasaporte.html?naveId=' + id
	)

	comprobar(
		esperarCarga(),
		'Pasaporte cargado con datos reales'
	)

	// Guardar los datos visibles antes de simular errores.
	Map originales = [
		registro  : texto('#pp-registro-estado'),
		patente   : texto('#pp-patente-estado'),
		documentos: texto('#pp-documentos'),
		historial : texto('#pp-historial')
	]

	comprobar(
		originales.values().every { !it.isEmpty() },
		'Las cuatro secciones tienen contenido'
	)

	// Guardar la funcion api original.
	WebUI.executeJavaScript(
		'''
        window.__hu27OriginalApi = window.api;

        if (typeof window.__hu27OriginalApi !== 'function') {
            throw new Error('No se encontro la funcion api');
        }
        ''',
		null
	)

	// =================================================
	// PARTE 2 - SIMULAR FALLOS PARCIALES
	// =================================================

	List<Map> escenarios = [

		[
			nombre: 'Documentos',
			ruta: '/documentos',
			seccion: 'documentos',
			esperado: 'No disponible'
		],

		[
			nombre: 'Requisitos',
			ruta: '/documentos/requisitos',
			seccion: 'documentos',
			esperado: 'Requisitos no disponibles'
		],

		[
			nombre: 'Patente',
			ruta: '/patente-provisional',
			seccion: 'patente',
			esperado: 'No disponible'
		],

		[
			nombre: 'Historial',
			ruta: '/tramite/historial',
			seccion: 'historial',
			esperado: 'no disponible'
		]
	]

	Map selectores = [
		registro  : '#pp-registro-estado',
		patente   : '#pp-patente-estado',
		documentos: '#pp-documentos',
		historial : '#pp-historial'
	]

	escenarios.each { Map escenario ->

		println(
			'[HU27-06] Simulando fallo: ' + escenario.nombre
		)

		// Sustituir temporalmente una respuesta de API.
		// Todas las demas consultas continuan siendo reales.
		String rutaFallida =
			'/api/naves/' + id + escenario.ruta

		WebUI.executeJavaScript(
			'''
            window.__hu27Fallos = 0;

            const rutaFallida = arguments[0];

            window.api = async function(ruta, opciones) {
                if (ruta === rutaFallida) {
                    window.__hu27Fallos++;

                    return {
                        ok: false,
                        estado: 503,
                        datos: null
                    };
                }

                return window.__hu27OriginalApi(
                    ruta, opciones
                );
            };
            ''',
			[rutaFallida]
		)

		recargar()

		int fallos = (
			WebUI.executeJavaScript(
				'''
                return window.__hu27Fallos;
                ''',
				null
			) as Number
		).intValue()

		comprobar(
			fallos == 1,
			'Se intercepto exactamente una consulta: ' +
			escenario.nombre
		)

		String selectorAfectado =
			selectores[escenario.seccion]

		String contenidoAfectado = texto(selectorAfectado)

		comprobar(
			contenidoAfectado.toLowerCase().contains(
				escenario.esperado.toLowerCase()
			),
			'La seccion afectada indica indisponibilidad: ' +
			escenario.nombre
		)

		// Las secciones no afectadas deben mantener
		// exactamente el mismo contenido.
		selectores.each { nombre, selector ->

			if (nombre != escenario.seccion) {

				comprobar(
					texto(selector) == originales[nombre],
					'Se conserva ' + nombre +
					' cuando falla ' + escenario.nombre
				)
			}
		}

		// Restaurar la API original antes de la
		// siguiente simulacion.
		WebUI.executeJavaScript(
			'''
            window.api = window.__hu27OriginalApi;
            ''',
			null
		)

		recargar()

		comprobar(
			texto(selectorAfectado) ==
				originales[escenario.seccion],
			'La seccion se recupera: ' + escenario.nombre
		)
	}

	// =================================================
	// PARTE 3 - ACTUALIZACION AL RESTAURAR LA PAGINA
	// =================================================

	println('[HU27-06] Probando evento pageshow')

	// Registrar las API que se consultan nuevamente.
	WebUI.executeJavaScript(
		'''
        window.__hu27Llamadas = [];
        window.__hu27Pendientes = 0;

        window.api = async function(ruta, opciones) {
            window.__hu27Llamadas.push(ruta);
            window.__hu27Pendientes++;

            try {
                return await window.__hu27OriginalApi(
                    ruta, opciones
                );
            } finally {
                window.__hu27Pendientes--;
            }
        };

        const evento = new PageTransitionEvent(
            'pageshow',
            { persisted: true }
        );

        window.dispatchEvent(evento);
        ''',
		null
	)

	// Esperar a que termine la nueva consulta.
	boolean actualizado = false

	for (int intento = 0; intento < 80; intento++) {

		boolean listo = WebUI.executeJavaScript(
			'''
            const p = document.querySelector('#pasaporte');

            return window.__hu27Llamadas.length >= 7 &&
                   window.__hu27Pendientes === 0 &&
                   p.getAttribute('aria-busy') === 'false';
            ''',
			null
		) == true

		if (listo) {
			actualizado = true
			break
		}

		WebUI.delay(0.25)
	}

	comprobar(
		actualizado,
		'pageshow persisted provoca nuevas consultas'
	)

	def llamadas = WebUI.executeJavaScript(
		'''
        return window.__hu27Llamadas;
        ''',
		null
	)

	comprobar(
		llamadas.contains('/api/auth/sesion'),
		'Se vuelve a verificar la sesion'
	)

	comprobar(
		llamadas.contains('/api/naves/' + id),
		'Se vuelve a consultar la nave'
	)

	comprobar(
		llamadas.contains(
			'/api/naves/' + id + '/documentos'
		),
		'Se vuelve a consultar la documentacion'
	)

	comprobar(
		llamadas.contains(
			'/api/naves/' + id + '/patente-provisional'
		),
		'Se vuelve a consultar la patente'
	)

	comprobar(
		llamadas.contains(
			'/api/naves/' + id + '/tramite/historial'
		),
		'Se vuelve a consultar el historial'
	)

	// Comprobar que los datos recuperados siguen
	// coincidiendo con la informacion original.
	selectores.each { nombre, selector ->

		comprobar(
			texto(selector) == originales[nombre],
			'Datos actualizados correctamente: ' + nombre
		)
	}

	// Restaurar la funcion original.
	WebUI.executeJavaScript(
		'''
        window.api = window.__hu27OriginalApi;
        ''',
		null
	)

	println('==========================================')
	println('HU27-06: FALLOS Y ACTUALIZACION APROBADOS')
	println('==========================================')

} finally {
	WebUI.closeBrowser()
}
