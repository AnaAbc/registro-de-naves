// HU-27 (Navecitas ID): reglas del pasaporte digital y carga con API simulada.
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const CODIGO = fs.readFileSync('src/main/resources/static/js/pasaporte.js', 'utf8');
const escapar = t => String(t ?? '').replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;');

/** Contexto sin DOM: solo las funciones puras. */
function reglas() {
  const contexto = vm.createContext({ escapar });
  vm.runInContext(CODIGO, contexto);
  return contexto;
}

/** Contexto con elementos falsos y una API que responde por ruta. */
function pagina({ rol = 'AGENTE_NAVIERO', naveId = '7', rutas = {} } = {}) {
  const elementos = new Map();
  const nuevo = () => {
    const clases = new Set();
    const atributos = {};
    return {
      innerHTML: '', textContent: '', href: '', hidden: false, dataset: {}, children: [], eventos: {},
      classList: { add: c => clases.add(c), remove: c => clases.delete(c), contains: c => clases.has(c), toggle(c, f) { f ? clases.add(c) : clases.delete(c); } },
      setAttribute(n, v) { atributos[n] = String(v); }, getAttribute: n => atributos[n] ?? null,
      addEventListener(t, f) { this.eventos[t] = f; }
    };
  };
  const $ = id => { if (!elementos.has(id)) elementos.set(id, nuevo()); return elementos.get(id); };
  const llamadas = [];
  const respuestas = {
    '/api/auth/sesion': { ok: true, estado: 200, datos: { autenticado: true, rol, nombreCompleto: 'Persona' } },
    ...rutas
  };
  const contexto = vm.createContext({
    $, escapar, encodeURIComponent, Promise, Date, Number, String, Array, Object, isNaN,
    parametro: () => naveId,
    mostrar(e, estado, texto) { e.dataset.estado = estado; e.textContent = texto; },
    ocultar(e) { delete e.dataset.estado; e.textContent = ''; },
    pintarSesion() {},
    location: { href: '' },
    window: { matchMedia: () => ({ matches: true }), addEventListener() {} },
    document: { title: '', querySelectorAll: () => [] },
    async api(ruta) {
      llamadas.push(ruta);
      if (ruta in respuestas) {
        const r = respuestas[ruta];
        if (r instanceof Error) throw r;
        return r;
      }
      return { ok: false, estado: 404, datos: null };
    }
  });
  vm.runInContext(CODIGO, contexto);
  return { $, llamadas, contexto, cargar: () => contexto.cargarPasaporte() };
}

const NAVE = { id: 7, nombre: 'Océano <b>Azul</b>', tipo: 'CARGA', servicio: 'INTERNACIONAL', tonelajeBruto: 12500,
  tonelajeNeto: null, eslora: 180.5, manga: 28, puntal: null, anioConstruccion: 2015, lugarConstruccion: 'Corea',
  materialCasco: 'Acero', tipoPropulsion: null, potenciaKw: 9000, estado: 'ABANDERADA', estadoTramite: 'APROBADA' };
const ok = datos => ({ ok: true, estado: 200, datos });
const base = '/api/naves/7';
function rutasCompletas(extra = {}) {
  return {
    [base]: ok(NAVE),
    [base + '/tramite']: ok({ naveId: 7, estado: 'APROBADA' }),
    [base + '/tramite/historial']: ok([
      { fecha: '2026-10-01T10:00:00Z', usuario: 'ana@correo.pa', rol: 'AGENTE_NAVIERO', accion: 'PRESENTAR', observacion: 'nota privada' },
      { fecha: '2026-10-05T10:00:00Z', usuario: 'dgmm@correo.pa', rol: 'FUNCIONARIO_DGMM', accion: 'APROBAR', observacion: null }
    ]),
    [base + '/documentos']: ok([
      { tipo: 'CERTIFICADO_PROPIEDAD', vigente: true, estado: 'APROBADO' },
      { tipo: 'ITC', vigente: true, estado: 'APROBADO' },
      { tipo: 'ITC', vigente: false, estado: 'OBSERVADO' }
    ]),
    [base + '/documentos/requisitos']: ok([
      { tipo: 'CERTIFICADO_PROPIEDAD', estado: 'OBLIGATORIO' }, { tipo: 'ITC', estado: 'OBLIGATORIO' },
      { tipo: 'PODER_NOTARIAL', estado: 'NO_APLICA' }
    ]),
    [base + '/patente-provisional']: ok({ habilitada: true, solicitud: { id: 2, estado: 'APROBADA' },
      emision: { numero: 'PP-0042', fecha: '2026-11-02T12:00:00Z', funcionario: 'Funcionario Privado' },
      historial: [{ fecha: '2026-11-02T12:00:00Z', actor: 'Funcionario Privado', rol: 'FUNCIONARIO_DGMM', accion: 'APROBAR_EMITIR', observacion: 'interna' }] }),
    [base + '/propietarios']: ok([{ nombre: 'Naviera Istmo S.A.', tipo: 'JURIDICA', identificacion: '155-PRIVADO', correo: 'x@y.pa', telefono: '6000-0000' }]),
    [base + '/agente-residente']: ok({ nombre: 'Lcda. Pérez', identificacion: '8-PRIVADO', domicilio: 'Calle 50' }),
    ...extra
  };
}

// ---------- Reglas puras ----------
test('CA-02: identificador NAV- con seis dígitos y naveId solo entero positivo', () => {
  const r = reglas();
  assert.equal(r.ppIdPresentacion(7), 'NAV-000007');
  assert.equal(r.ppIdPresentacion(1234567), 'NAV-1234567');
  assert.equal(r.ppIdValido('42'), 42);
  for (const malo of ['0', '-3', 'abc', '1.5', '', null, '7; drop', '01']) assert.equal(r.ppIdValido(malo), null, String(malo));
});

test('ficha: nulos como "No registrado" y unidades', () => {
  const r = reglas();
  assert.equal(r.ppValor(null), 'No registrado');
  assert.equal(r.ppValor('', 'm'), 'No registrado');
  assert.match(r.ppValor(180.5, 'm'), /^180[.,]5 m$/);
  assert.equal(r.ppAnio(2015), '2015');
});

test('CA-05: registro usa el estado del trámite, no el de la nave', () => {
  const r = reglas();
  assert.equal(r.ppEstadoRegistro('APROBADA').texto, 'Aprobado');
  assert.equal(r.ppEstadoRegistro('OBSERVADA').tono, 'aviso');
  assert.equal(r.ppEstadoRegistro(null).texto, 'Sin trámite');
});

test('CA-06: patente nunca dice "Emitida" sin emisión', () => {
  const r = reglas();
  assert.equal(r.ppEstadoPatente(null).texto, 'No disponible');
  assert.equal(r.ppEstadoPatente({ habilitada: false, motivo: 'Registro no aprobado', solicitud: null }).texto, 'No habilitada');
  assert.equal(r.ppEstadoPatente({ habilitada: false, motivo: 'Registro no aprobado', solicitud: null }).nota, 'Registro no aprobado');
  assert.equal(r.ppEstadoPatente({ habilitada: true, solicitud: null }).texto, 'Sin solicitud');
  assert.equal(r.ppEstadoPatente({ habilitada: true, solicitud: { estado: 'BORRADOR' } }).texto, 'En preparación');
  assert.equal(r.ppEstadoPatente({ habilitada: true, solicitud: { estado: 'EN_REVISION' } }).texto, 'En revisión');
  assert.equal(r.ppEstadoPatente({ habilitada: true, solicitud: { estado: 'SUBSANACION' } }).texto, 'Requiere subsanación');
  const sinEmision = r.ppEstadoPatente({ habilitada: true, solicitud: { estado: 'APROBADA' }, emision: null });
  assert.notEqual(sinEmision.texto, 'Emitida');
  assert.doesNotMatch(sinEmision.texto + sinEmision.nota, /emitida/i);
  assert.equal(r.ppEstadoPatente({ habilitada: true, solicitud: { estado: 'APROBADA' }, emision: { numero: 'PP-1', fecha: '2026-11-02' } }).texto, 'Emitida');
});

test('CA-07: solo vigentes; faltante = obligatorio sin vigente; "Completa" solo con todo aprobado', () => {
  const r = reglas();
  const reqs = [{ tipo: 'CERTIFICADO_PROPIEDAD', estado: 'OBLIGATORIO' }, { tipo: 'ITC', estado: 'OBLIGATORIO' }, { tipo: 'SMC', estado: 'NO_APLICA' }];
  let res = r.ppResumenDocumentos([{ tipo: 'CERTIFICADO_PROPIEDAD', vigente: true, estado: 'APROBADO' },
    { tipo: 'ITC', vigente: false, estado: 'APROBADO' }], reqs);
  assert.deepEqual([...res.faltantes], ['ITC']);
  assert.equal(res.estado.texto, 'Incompleta');
  assert.equal(res.conteo.APROBADO, 1);

  res = r.ppResumenDocumentos([{ tipo: 'CERTIFICADO_PROPIEDAD', vigente: true, estado: 'APROBADO' },
    { tipo: 'ITC', vigente: true, estado: 'OBSERVADO' }], reqs);
  assert.equal(res.estado.texto, 'Con observaciones');

  res = r.ppResumenDocumentos([{ tipo: 'CERTIFICADO_PROPIEDAD', vigente: true, estado: 'APROBADO' },
    { tipo: 'ITC', vigente: true, estado: 'PENDIENTE' }], reqs);
  assert.equal(res.estado.texto, 'Pendiente de revisión');

  const conRevision = [...reqs, { tipo: 'PODER_NOTARIAL', estado: 'REQUIERE_REVISION' }];
  const todos = [{ tipo: 'CERTIFICADO_PROPIEDAD', vigente: true, estado: 'APROBADO' }, { tipo: 'ITC', vigente: true, estado: 'APROBADO' }];
  assert.equal(r.ppResumenDocumentos(todos, conRevision).estado.texto, 'Requisitos por revisar');
  assert.equal(r.ppResumenDocumentos(todos, reqs).estado.texto, 'Completa');
  assert.equal(r.ppResumenDocumentos(null, reqs).estado.texto, 'No disponible');
  assert.notEqual(r.ppResumenDocumentos(todos, null).estado.texto, 'Completa');
});

test('CA-09: historial combinado, del más reciente al más antiguo, sin nombres ni observaciones', () => {
  const r = reglas();
  const eventos = r.ppHistorial(
    [{ fecha: '2026-10-01T10:00:00Z', usuario: 'ana@correo.pa', rol: 'AGENTE_NAVIERO', accion: 'PRESENTAR', observacion: 'privada' }],
    { solicitud: { estado: 'EN_REVISION' }, historial: [{ fecha: '2026-11-01T10:00:00Z', actor: 'Privado', rol: 'AGENTE_NAVIERO', accion: 'ENVIAR', observacion: 'x' },
      { fecha: '2026-11-03T10:00:00Z', actor: 'Privado', rol: 'FUNCIONARIO_DGMM', accion: 'REVISAR_OBSERVAR' }] });
  assert.deepEqual([...eventos.map(e => e.accion)], ['Evidencia de patente revisada', 'Patente enviada a revisión', 'Solicitud de registro presentada']);
  assert.deepEqual([...eventos.map(e => e.origen)], ['Patente', 'Patente', 'Registro']);
  const texto = JSON.stringify(eventos);
  for (const privado of ['ana@correo.pa', 'Privado', 'privada', 'observacion', 'usuario', 'actor']) assert.ok(!texto.includes(privado), privado);
  // Sin solicitud de patente no se usa su historial.
  assert.equal(r.ppHistorial([], { solicitud: null, historial: [{ fecha: '2026-11-01', accion: 'CREAR' }] }).length, 0);
});

// ---------- Carga completa con API simulada ----------
test('agente: muestra todo, escapa texto y solo nombres de propietario y agente', async () => {
  const p = pagina({ rutas: rutasCompletas() });
  await p.cargar();
  assert.equal(p.$('pp-nombre').textContent, NAVE.nombre);           // textContent: no se interpreta HTML
  assert.equal(p.$('pp-id').textContent, 'NAV-000007');
  assert.match(p.$('pp-chip-registro').innerHTML, /Registro aprobado/);
  assert.match(p.$('pp-patente-estado').innerHTML, /Emitida/);
  assert.equal(p.$('pp-ver-patente').href, '/patente-provisional.html?naveId=7');
  assert.equal(p.$('pp-volver').href, '/expediente.html?naveId=7');
  assert.match(p.$('pp-documentos').innerHTML, /Completa/);
  assert.match(p.$('pp-documentos').innerHTML, /expediente\.html\?naveId=7#seccion-documentos/);
  assert.match(p.$('pp-ficha').innerHTML, /No registrado/);
  assert.equal(p.$('pp-seccion-propietarios').hidden, false);
  const personas = p.$('pp-personas').innerHTML;
  assert.ok(personas.includes('Naviera Istmo S.A.') && personas.includes('Lcda. Pérez'));
  for (const privado of ['155-PRIVADO', 'x@y.pa', '6000-0000', '8-PRIVADO', 'Calle 50']) assert.ok(!personas.includes(privado), privado);
  const historial = p.$('pp-historial').innerHTML;
  assert.ok(historial.includes('Patente provisional emitida'));
  for (const privado of ['ana@correo.pa', 'nota privada', 'Funcionario Privado', 'interna']) assert.ok(!historial.includes(privado), privado);
  assert.equal(p.$('pp-contenido').classList.contains('oculto'), false);
  assert.equal(p.$('pasaporte').getAttribute('aria-busy'), 'false');
});

for (const rol of ['FUNCIONARIO_DGMM', 'AUDITOR']) {
  test(`CA-10 ${rol}: no consulta ni muestra propietarios ni agente`, async () => {
    const p = pagina({ rol, rutas: rutasCompletas() });
    await p.cargar();
    assert.ok(!p.llamadas.some(r => r.endsWith('/propietarios') || r.endsWith('/agente-residente')));
    assert.equal(p.$('pp-seccion-propietarios').hidden, true);
    assert.equal(p.$('pp-personas').innerHTML, '');
    assert.match(p.$('pp-patente-estado').innerHTML, /Emitida/);
  });
}

test('nave ajena (403): no se muestran datos ni se consultan otras API', async () => {
  const p = pagina({ rutas: { [base]: { ok: false, estado: 403, datos: { mensaje: 'Prohibido' } } } });
  await p.cargar();
  assert.deepEqual([...p.llamadas], ['/api/auth/sesion', base]);
  assert.equal(p.$('pp-contenido').classList.contains('oculto'), true);
  assert.match(p.$('pp-estado').textContent, /no está disponible/);
  assert.equal(p.$('pp-nombre').textContent, '');
});

test('nave inexistente (404) y naveId inválido', async () => {
  let p = pagina({ rutas: {} });
  await p.cargar();
  assert.match(p.$('pp-estado').textContent, /No se encontró/);
  p = pagina({ naveId: 'abc' });
  await p.cargar();
  assert.equal(p.llamadas.length, 0);
  assert.match(p.$('pp-estado').textContent, /nave válida/);
});

test('administrador: la página no consulta la nave', async () => {
  const p = pagina({ rol: 'ADMINISTRADOR', rutas: rutasCompletas() });
  await p.cargar();
  assert.deepEqual([...p.llamadas], ['/api/auth/sesion']);
  assert.match(p.$('pp-estado').textContent, /Su rol no puede/);
});

test('CA-12: si una sección falla, las demás se muestran y esa dice "No disponible"', async () => {
  const p = pagina({ rutas: rutasCompletas({
    [base + '/documentos']: new Error('sin red'),
    [base + '/patente-provisional']: { ok: false, estado: 500, datos: null },
    [base + '/tramite']: { ok: false, estado: 500, datos: null }
  }) });
  await p.cargar();
  assert.equal(p.$('pp-contenido').classList.contains('oculto'), false);
  assert.match(p.$('pp-documentos').innerHTML, /No disponible/);
  assert.match(p.$('pp-patente-estado').innerHTML, /No disponible/);
  // Sin /tramite se usa el estadoTramite real de la nave.
  assert.match(p.$('pp-registro-estado').innerHTML, /Aprobado/);
  assert.match(p.$('pp-ficha').innerHTML, /Carga/);
});

test('agente sin agente residente (404) lo dice sin inventar datos', async () => {
  const p = pagina({ rutas: rutasCompletas({ [base + '/agente-residente']: { ok: false, estado: 404, datos: null } }) });
  await p.cargar();
  assert.match(p.$('pp-personas').innerHTML, /Sin agente residente designado/);
});

test('historial largo: muestra 6 y ofrece "Ver historial completo"', async () => {
  const largo = Array.from({ length: 9 }, (_, i) => ({ fecha: `2026-10-${String(i + 1).padStart(2, '0')}T10:00:00Z`, rol: 'FUNCIONARIO_DGMM', accion: 'OBSERVAR' }));
  const p = pagina({ rutas: rutasCompletas({ [base + '/tramite/historial']: ok(largo),
    [base + '/patente-provisional']: ok({ habilitada: true, solicitud: null, historial: [] }) }) });
  await p.cargar();
  const html = p.$('pp-historial').innerHTML;
  assert.equal((html.match(/pp-evento--extra/g) || []).length, 3);
  assert.match(html, /Ver historial completo \(9\)/);
});

test('el aviso académico está siempre en la página', () => {
  const html = fs.readFileSync('src/main/resources/static/pasaporte.html', 'utf8');
  assert.match(html, /id="pp-aviso"[\s\S]*Información de carácter académico\. Sin validez oficial\./);
  const expediente = fs.readFileSync('src/main/resources/static/expediente.html', 'utf8');
  assert.match(expediente, /id="tarjeta-pasaporte"/);
  assert.ok(expediente.indexOf('id="tarjeta-pasaporte"') > expediente.indexOf('id="tarjeta-nave"'));
  assert.ok(expediente.indexOf('id="tarjeta-pasaporte"') < expediente.indexOf('id="seccion-propietarios"'));
});
