
import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.webui.driver.DriverFactory
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType

import org.openqa.selenium.chrome.ChromeDriver
import org.openqa.selenium.chrome.ChromeOptions

// =====================================================
// HU27_07 - DISENO ADAPTABLE
// =====================================================

String base = 'http://localhost:8080'
String correo = 'agente@navesitas.pa'

String clave = System.getenv('NAVESITAS_CLAVE') ?:
			   'Navesitas2026*'

String id = naveId.toString().trim()

assert id ==~ /[1-9][0-9]*/ :
	'Debe configurar un ID de nave valido.'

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

	println('[HU27-07] OK: ' + mensaje)
}

// Esperar a que el pasaporte termine de cargar.
def esperarCarga = {

	boolean listo = false

	for (int intento = 0; intento < 60; intento++) {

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

// Obtener información real del viewport.
def datosPantalla = {

	return WebUI.executeJavaScript(
		'''
        const secciones = Array.from(
            document.querySelectorAll('.pp-seccion')
        ).filter(e => {
            return !e.hidden &&
                   e.getClientRects().length > 0;
        });

        const columnas = Array.from(
            document.querySelectorAll('.pp-columna')
        ).map(e => {
            const r = e.getBoundingClientRect();

            return {
                left: r.left,
                right: r.right,
                top: r.top,
                bottom: r.bottom,
                width: r.width
            };
        });

        return {
            ancho: window.innerWidth,
            alto: window.innerHeight,
            documento: document.documentElement.scrollWidth,
            cuerpo: document.body.scrollWidth,
            secciones: secciones.length,
            abiertas: secciones.filter(e => e.open).length,
            columnas: columnas,
            contenidoVisible:
                !document.querySelector('#pp-contenido')
                    .classList.contains('oculto')
        };
        ''',
		null
	)
}

// =====================================================
// CREAR CHROME DRIVER PROPIO
// =====================================================

// Evitamos convertir el driver decorado de Katalon.
// Registramos directamente un ChromeDriver compatible
// con los comandos de Chrome DevTools.

ChromeOptions opciones = new ChromeOptions()

opciones.addArguments('--no-first-run')
opciones.addArguments('--no-default-browser-check')

ChromeDriver driver = new ChromeDriver(opciones)

DriverFactory.changeWebDriver(driver)

// =====================================================
// EJECUCION
// =====================================================

try {

	// ================================================
	// INICIAR SESION
	// ================================================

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
		'Sesion del agente iniciada correctamente'
	)

	// ================================================
	// RESOLUCIONES A PROBAR
	// ================================================

	List<Map> resoluciones = [

		[
			ancho: 320,
			alto: 700,
			tipo: 'movil'
		],

		[
			ancho: 390,
			alto: 844,
			tipo: 'movil'
		],

		[
			ancho: 768,
			alto: 900,
			tipo: 'escritorio'
		],

		[
			ancho: 1024,
			alto: 768,
			tipo: 'escritorio'
		],

		[
			ancho: 1440,
			alto: 900,
			tipo: 'escritorio'
		]
	]

	// ================================================
	// VERIFICAR CADA RESOLUCION
	// ================================================

	resoluciones.each { Map r ->

		int ancho = r.ancho as int
		int alto = r.alto as int

		println('======================================')
		println(
			'[HU27-07] Probando ' +
			ancho + 'x' + alto
		)

		// Emulacion mediante Chrome DevTools.
		driver.executeCdpCommand(
			'Emulation.setDeviceMetricsOverride',
			[
				width: ancho,
				height: alto,
				deviceScaleFactor: 1,
				mobile: false
			]
		)

		WebUI.delay(0.3)

		// Recargamos la pagina en cada resolucion
		// para comprobar el estado inicial.
		WebUI.navigateToUrl(
			base + '/pasaporte.html?naveId=' + id
		)

		comprobar(
			esperarCarga(),
			'Pasaporte cargado a ' + ancho + 'px'
		)

		def pantalla = datosPantalla()

		println(
			'[HU27-07] Solicitado: ' +
			ancho + 'x' + alto +
			' | Real: ' +
			pantalla.ancho + 'x' + pantalla.alto
		)

		println(
			'[HU27-07] Ancho documento: ' +
			pantalla.documento +
			' | Ancho body: ' +
			pantalla.cuerpo
		)

		// ============================================
		// COMPROBAR VIEWPORT REAL
		// ============================================

		comprobar(
			Math.abs(
				(pantalla.ancho as int) - ancho
			) <= 2,
			'Ancho de viewport correcto: ' + ancho
		)

		comprobar(
			Math.abs(
				(pantalla.alto as int) - alto
			) <= 2,
			'Alto de viewport correcto: ' + alto
		)

		// ============================================
		// COMPROBAR CONTENIDO
		// ============================================

		comprobar(
			pantalla.contenidoVisible == true,
			'Contenido del pasaporte visible'
		)

		comprobar(
			pantalla.secciones > 0,
			'Secciones del pasaporte presentes'
		)

		// ============================================
		// SIN DESBORDAMIENTO HORIZONTAL
		// ============================================

		comprobar(
			pantalla.documento <= pantalla.ancho + 2 &&
			pantalla.cuerpo <= pantalla.ancho + 2,
			'Sin desplazamiento horizontal a ' +
			ancho + 'px'
		)

		// ============================================
		// COMPROBACIONES PARA MOVIL
		// ============================================

		if (r.tipo == 'movil') {

			comprobar(
				pantalla.abiertas == 0,
				'Secciones inicialmente cerradas'
			)

			comprobar(
				pantalla.columnas.size() == 2,
				'Dos contenedores principales presentes'
			)

			def primera = pantalla.columnas[0]
			def segunda = pantalla.columnas[1]

			comprobar(
				segunda.top >= primera.bottom - 2,
				'Columnas apiladas verticalmente'
			)

			// Verificar apertura de un desplegable.
			String selector =
				'.pp-seccion:not([hidden])'

			WebUI.click(
				css(selector + ' > summary')
			)

			boolean abierta = WebUI.executeJavaScript(
				'''
                const seccion = document.querySelector(
                    '.pp-seccion:not([hidden])'
                );

                return seccion !== null && seccion.open;
                ''',
				null
			) == true

			comprobar(
				abierta,
				'Desplegable movil se abre'
			)

			// Verificar cierre.
			WebUI.click(
				css(selector + ' > summary')
			)

			boolean cerrada = WebUI.executeJavaScript(
				'''
                const seccion = document.querySelector(
                    '.pp-seccion:not([hidden])'
                );

                return seccion !== null && !seccion.open;
                ''',
				null
			) == true

			comprobar(
				cerrada,
				'Desplegable movil se cierra'
			)

		} else {

			// El breakpoint del proyecto es 768px.
			comprobar(
				pantalla.abiertas == pantalla.secciones,
				'Secciones abiertas en escritorio'
			)
		}

		// ============================================
		// IDENTIFICADOR DEL PASAPORTE
		// ============================================

		String identificadorEsperado =
			'NAV-' + id.padLeft(6, '0')

		String identificadorVisible =
			WebUI.getText(
				css('#pp-id')
			).trim()

		comprobar(
			identificadorVisible == identificadorEsperado,
			'Identificador correcto: ' +
			identificadorEsperado
		)

		// ============================================
		// AVISO ACADEMICO
		// ============================================

		String aviso = WebUI.getText(
			css('#pp-aviso')
		)

		comprobar(
			aviso.contains('Sin validez oficial'),
			'Aviso academico presente'
		)

		println(
			'[HU27-07] RESOLUCION APROBADA: ' +
			ancho + 'x' + alto
		)
	}

	// ================================================
	// RESULTADO FINAL
	// ================================================

	println('==========================================')
	println('HU27-07: DISENO ADAPTABLE APROBADO')
	println('==========================================')

} finally {

	// El driver se cierra incluso si falla
	// alguna comprobacion.
	WebUI.closeBrowser()
}
