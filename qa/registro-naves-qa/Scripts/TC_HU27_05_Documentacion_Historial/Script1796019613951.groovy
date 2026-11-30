
import navesitas.Hu13

import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.testobject.ConditionType

// =====================================================
// HU27_05 - DOCUMENTACION E HISTORIAL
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
	println('[HU27-05] OK: ' + mensaje)
}

// =====================================================
// PARTE 1 - CONSULTAR DATOS REALES
// =====================================================

String sesion = Hu13.login(correo)
assert sesion : 'No se pudo autenticar el agente.'

def rNave = Hu13.pedir(sesion, '/api/naves/' + id)

comprobar(
	rNave.getStatusCode() == 200,
	'Nave disponible para el agente'
)

String ruta = '/api/naves/' + id

def rDocumentos = Hu13.pedir(
	sesion,
	ruta + '/documentos'
)

def rRequisitos = Hu13.pedir(
	sesion,
	ruta + '/documentos/requisitos'
)

def rHistorial = Hu13.pedir(
	sesion,
	ruta + '/tramite/historial'
)

def rPatente = Hu13.pedir(
	sesion,
	ruta + '/patente-provisional'
)

def documentosReales =
	rDocumentos.getStatusCode() == 200
		? Hu13.json(rDocumentos)
		: null

def requisitosReales =
	rRequisitos.getStatusCode() == 200
		? Hu13.json(rRequisitos)
		: null

def historialReal =
	rHistorial.getStatusCode() == 200
		? Hu13.json(rHistorial)
		: null

def patenteReal =
	rPatente.getStatusCode() == 200
		? Hu13.json(rPatente)
		: null

println('[HU27-05] HTTP documentos: ' +
	rDocumentos.getStatusCode())

println('[HU27-05] HTTP requisitos: ' +
	rRequisitos.getStatusCode())

println('[HU27-05] HTTP historial: ' +
	rHistorial.getStatusCode())

println('[HU27-05] HTTP patente: ' +
	rPatente.getStatusCode())

// =====================================================
// PARTE 2 - ABRIR PASAPORTE REAL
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
		'Sesion web iniciada correctamente'
	)

	WebUI.navigateToUrl(
		base + '/pasaporte.html?naveId=' + id
	)

	boolean cargado = false

	for (int intento = 0; intento < 50; intento++) {

		boolean listo = WebUI.executeJavaScript(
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

		if (listo) {
			cargado = true
			break
		}

		WebUI.delay(0.5)
	}

	comprobar(
		cargado,
		'Pasaporte digital cargado'
	)

	// =================================================
	// ESCENARIO 1 - DOCUMENTACION REAL
	// =================================================

	def resumenReal = WebUI.executeJavaScript(
		'''
        return ppResumenDocumentos(
            arguments[0],
            arguments[1]
        );
        ''',
		[documentosReales, requisitosReales]
	)

	String estadoVisible = WebUI.executeJavaScript(
		'''
        const chip = document.querySelector(
            '#pp-documentos .pp-docs__general .pp-chip'
        );

        return chip ? chip.textContent.trim() : '';
        ''',
		null
	).toString()

	if (resumenReal.disponible == true) {

		comprobar(
			estadoVisible == resumenReal.estado.texto,
			'Estado documental real correcto'
		)

		def conteosVisibles = WebUI.executeJavaScript(
			'''
            return Array.from(
                document.querySelectorAll(
                    '#pp-documentos .pp-docs__conteo .pp-cifra'
                )
            ).map(e => Number(e.textContent.trim()));
            ''',
			null
		)

		comprobar(
			conteosVisibles.size() == 3,
			'Tres contadores documentales visibles'
		)

		comprobar(
			conteosVisibles[0] == resumenReal.conteo.APROBADO,
			'Conteo real de aprobados correcto'
		)

		comprobar(
			conteosVisibles[1] == resumenReal.conteo.PENDIENTE,
			'Conteo real de pendientes correcto'
		)

		comprobar(
			conteosVisibles[2] == resumenReal.conteo.OBSERVADO,
			'Conteo real de observados correcto'
		)

	} else {

		comprobar(
			WebUI.getText(css('#pp-documentos'))
				.contains('No disponible'),
			'Fallo documental mostrado como No disponible'
		)
	}

	// =================================================
	// ESCENARIO 2 - SOLO VERSIONES VIGENTES
	// =================================================

	List documentos = [
		[
			tipo: 'CERTIFICADO',
			estado: 'OBSERVADO',
			vigente: false
		],
		[
			tipo: 'CERTIFICADO',
			estado: 'APROBADO',
			vigente: true
		],
		[
			tipo: 'SMC',
			estado: 'PENDIENTE',
			vigente: true
		]
	]

	List requisitos = [
		[tipo: 'CERTIFICADO', estado: 'OBLIGATORIO'],
		[tipo: 'SMC', estado: 'OBLIGATORIO']
	]

	def resumen = WebUI.executeJavaScript(
		'''
        return ppResumenDocumentos(
            arguments[0],
            arguments[1]
        );
        ''',
		[documentos, requisitos]
	)

	comprobar(
		resumen.conteo.APROBADO == 1,
		'Documento vigente aprobado contabilizado'
	)

	comprobar(
		resumen.conteo.PENDIENTE == 1,
		'Documento vigente pendiente contabilizado'
	)

	comprobar(
		resumen.conteo.OBSERVADO == 0,
		'Version anterior observada excluida'
	)

	comprobar(
		resumen.estado.texto == 'Pendiente de revisión',
		'Obligatorio pendiente impide estado Completa'
	)

	// =================================================
	// ESCENARIO 3 - DOCUMENTOS FALTANTES
	// =================================================

	List requisitosConFaltante = requisitos + [
		[tipo: 'ITC', estado: 'OBLIGATORIO']
	]

	def faltantes = WebUI.executeJavaScript(
		'''
        return ppResumenDocumentos(
            arguments[0],
            arguments[1]
        );
        ''',
		[documentos, requisitosConFaltante]
	)

	comprobar(
		faltantes.faltantes.contains('ITC'),
		'Requisito ITC faltante identificado'
	)

	comprobar(
		faltantes.estado.texto == 'Incompleta',
		'Documentacion faltante se muestra Incompleta'
	)

	// =================================================
	// ESCENARIO 4 - DOCUMENTO OBSERVADO
	// =================================================

	List docsObservados = [
		[
			tipo: 'CERTIFICADO',
			estado: 'APROBADO',
			vigente: true
		],
		[
			tipo: 'SMC',
			estado: 'OBSERVADO',
			vigente: true
		]
	]

	def observados = WebUI.executeJavaScript(
		'''
        return ppResumenDocumentos(
            arguments[0],
            arguments[1]
        );
        ''',
		[docsObservados, requisitos]
	)

	comprobar(
		observados.observados.contains('SMC'),
		'Documento SMC observado identificado'
	)

	comprobar(
		observados.estado.texto == 'Con observaciones',
		'Estado documental Con observaciones'
	)

	// =================================================
	// ESCENARIO 5 - REQUISITOS POR REVISAR
	// =================================================

	List docsAprobados = [
		[
			tipo: 'CERTIFICADO',
			estado: 'APROBADO',
			vigente: true
		],
		[
			tipo: 'SMC',
			estado: 'APROBADO',
			vigente: true
		]
	]

	List requisitosRevision = requisitos + [
		[tipo: 'ITC', estado: 'REQUIERE_REVISION']
	]

	def revision = WebUI.executeJavaScript(
		'''
        return ppResumenDocumentos(
            arguments[0],
            arguments[1]
        );
        ''',
		[docsAprobados, requisitosRevision]
	)

	comprobar(
		revision.revision.contains('ITC'),
		'ITC requiere revision de aplicabilidad'
	)

	comprobar(
		revision.estado.texto == 'Requisitos por revisar',
		'Estado Requisitos por revisar correcto'
	)

	// =================================================
	// ESCENARIO 6 - DOCUMENTACION COMPLETA
	// =================================================

	def completos = WebUI.executeJavaScript(
		'''
        return ppResumenDocumentos(
            arguments[0],
            arguments[1]
        );
        ''',
		[docsAprobados, requisitos]
	)

	comprobar(
		completos.estado.texto == 'Completa',
		'Todos los obligatorios aprobados: Completa'
	)

	comprobar(
		completos.faltantes.isEmpty() &&
		completos.observados.isEmpty() &&
		completos.revision.isEmpty(),
		'Sin faltantes, observaciones ni revisiones'
	)

	// =================================================
	// ESCENARIO 7 - INFORMACION NO DISPONIBLE
	// =================================================

	def sinDocumentos = WebUI.executeJavaScript(
		'''
        return ppResumenDocumentos(null, []);
        ''',
		null
	)

	comprobar(
		sinDocumentos.estado.texto == 'No disponible',
		'Error de documentos no genera Completa'
	)

	def sinRequisitos = WebUI.executeJavaScript(
		'''
        return ppResumenDocumentos(arguments[0], null);
        ''',
		[docsAprobados]
	)

	comprobar(
		sinRequisitos.estado.texto ==
			'Requisitos no disponibles',
		'Error de requisitos identificado'
	)

	// =================================================
	// ESCENARIO 8 - HISTORIAL REAL
	// =================================================

	def eventosReales = WebUI.executeJavaScript(
		'''
        return ppHistorial(
            arguments[0],
            arguments[1]
        );
        ''',
		[historialReal, patenteReal]
	)

	int eventosMostrados = (
		WebUI.executeJavaScript(
			'''
            return document.querySelectorAll(
                '#pp-lista-historial .pp-evento'
            ).length;
            ''',
			null
		) as Number
	).intValue()

	comprobar(
		eventosMostrados == eventosReales.size(),
		'Historial real contiene los movimientos esperados'
	)

	if (!eventosReales.isEmpty()) {

		String primerMovimiento = WebUI.executeJavaScript(
			'''
            return document.querySelector(
                '#pp-lista-historial .pp-evento b'
            )?.textContent.trim() || '';
            ''',
			null
		).toString()

		comprobar(
			primerMovimiento == eventosReales[0].accion,
			'Primer movimiento real correctamente ordenado'
		)

	} else {

		String textoHistorial = WebUI.getText(
			css('#pp-historial')
		)

		comprobar(
			textoHistorial.contains('Sin movimientos') ||
			textoHistorial.contains('No disponible'),
			'Historial vacio o no disponible identificado'
		)
	}

	// =================================================
	// ESCENARIO 9 - COMBINAR Y ORDENAR HISTORIALES
	// =================================================

	List historialRegistro = [
		[
			fecha: '2026-11-20T10:00:00Z',
			accion: 'ADMITIR',
			rol: 'FUNCIONARIO_DGMM',
			nombre: 'Dato privado de prueba',
			observacion: 'Observacion privada'
		],
		[
			fecha: '2026-11-25T10:00:00Z',
			accion: 'OBSERVAR',
			rol: 'FUNCIONARIO_DGMM'
		]
	]

	Map patentePrueba = [
		solicitud: [estado: 'EN_REVISION'],
		historial: [
			[
				fecha: '2026-11-28T10:00:00Z',
				accion: 'CAMBIO_ESTADO',
				rol: 'FUNCIONARIO_DGMM'
			],
			[
				fecha: '2026-11-22T10:00:00Z',
				accion: 'REVISAR_DOCUMENTO',
				rol: 'FUNCIONARIO_DGMM'
			]
		]
	]

	def eventos = WebUI.executeJavaScript(
		'''
        return ppHistorial(
            arguments[0],
            arguments[1]
        );
        ''',
		[historialRegistro, patentePrueba]
	)

	comprobar(
		eventos.size() == 4,
		'Historial de registro y patente combinado'
	)

	comprobar(
		eventos[0].origen == 'Patente' &&
		eventos[1].origen == 'Registro' &&
		eventos[2].origen == 'Patente' &&
		eventos[3].origen == 'Registro',
		'Historial ordenado de mas reciente a mas antiguo'
	)

	comprobar(
		eventos.every {
			!it.containsKey('nombre') &&
			!it.containsKey('observacion')
		},
		'Historial omite nombres y observaciones'
	)

	// =================================================
	// ESCENARIO 10 - SEIS MOVIMIENTOS INICIALES
	// =================================================

	def resultadoHTML = WebUI.executeJavaScript(
		'''
        const eventos = [];

        for (let i = 0; i < 8; i++) {
            eventos.push({
                fecha: '2026-11-' +
                       String(28 - i).padStart(2, '0') +
                       'T10:00:00Z',
                origen: i % 2 === 0 ? 'Registro' : 'Patente',
                accion: 'Movimiento QA ' + i,
                rol: 'Funcionario DGMM'
            });
        }

        const html = ppHtmlHistorial(eventos, true);

        const contenedor = document.createElement('div');
        contenedor.innerHTML = html;

        const items = Array.from(
            contenedor.querySelectorAll('.pp-evento')
        );

        const extras = items.filter(
            e => e.classList.contains('pp-evento--extra')
        );

        const boton = contenedor.querySelector(
            '#pp-ver-historial'
        );

        return {
            total: items.length,
            iniciales: items.length - extras.length,
            extras: extras.length,
            boton: boton !== null,
            expandido: boton?.getAttribute('aria-expanded'),
            etiqueta: boton?.textContent.trim()
        };
        ''',
		null
	)

	comprobar(
		resultadoHTML.total == 8,
		'Ocho movimientos renderizados'
	)

	comprobar(
		resultadoHTML.iniciales == 6 &&
		resultadoHTML.extras == 2,
		'Seis movimientos iniciales y dos adicionales'
	)

	comprobar(
		resultadoHTML.boton == true &&
		resultadoHTML.expandido == 'false',
		'Boton de historial completo inicialmente cerrado'
	)

	comprobar(
		resultadoHTML.etiqueta ==
			'Ver historial completo (8)',
		'Boton indica cantidad total de movimientos'
	)

	// =================================================
	// ESCENARIO 11 - EXPANSION DEL HISTORIAL REAL
	// =================================================

	if (eventosReales.size() > 6) {

		WebUI.click(css('#pp-ver-historial'))

		comprobar(
			WebUI.getAttribute(
				css('#pp-ver-historial'),
				'aria-expanded'
			) == 'true',
			'Historial real expandido'
		)

		WebUI.click(css('#pp-ver-historial'))

		comprobar(
			WebUI.getAttribute(
				css('#pp-ver-historial'),
				'aria-expanded'
			) == 'false',
			'Historial real contraido nuevamente'
		)

	} else {

		comprobar(
			!WebUI.executeJavaScript(
				'''
                return document.querySelector(
                    '#pp-ver-historial'
                ) !== null;
                ''',
				null
			),
			'Sin boton innecesario cuando hay seis eventos o menos'
		)
	}

	// =================================================
	// RESULTADO FINAL
	// =================================================

	println('==========================================')
	println('HU27-05: DOCUMENTOS E HISTORIAL APROBADOS')
	println('==========================================')

} finally {
	WebUI.closeBrowser()
}
