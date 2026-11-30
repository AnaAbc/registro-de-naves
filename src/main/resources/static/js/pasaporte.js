/* Navecitas ID (HU-27): pasaporte digital marítimo.

   Vista de SOLO LECTURA que reúne en una pantalla lo que ya existe en el
   registro y en la patente provisional. No crea ni cambia datos, no tiene
   API propia y no guarda nada en el navegador: cada visita vuelve a
   consultar las API existentes, que son las que deciden los permisos.

   Orden de carga (DISENO-HU27.md, sección 4):
   1. naveId válido y sesión con rol de lectura (agente, DGMM o auditor).
   2. GET /api/naves/{id}: si no autoriza (403/404), no se muestra nada.
   3. El resto en paralelo, cada sección con su propio manejo de fallos.
      Propietarios y agente residente solo para el agente: para la DGMM y el
      auditor ni siquiera se consultan (sus API usan exigirPropia).
   Todo texto del servidor pasa por escapar() o textContent. */

// ---------------------------------------------------------------
// Rótulos (los mismos textos que usan las otras pantallas)
// ---------------------------------------------------------------
var PP_ROLES_LECTURA = ['AGENTE_NAVIERO', 'FUNCIONARIO_DGMM', 'AUDITOR'];

var PP_TIPO_NAVE = { CARGA: 'Carga', PASAJEROS: 'Pasajeros', MIXTA: 'Mixta', TANQUERO: 'Tanquero',
  REMOLCADOR: 'Remolcador', PESQUERA: 'Pesquera' };
var PP_SERVICIO = { INTERNACIONAL: 'Internacional', CABOTAJE: 'Cabotaje' };
var PP_ESTADO_NAVE = { REGISTRADA: 'Registrada', DOCUMENTOS_CARGADOS: 'Documentos cargados',
  EN_REVISION: 'En revisión', ABANDERADA: 'Abanderada', RECHAZADA: 'Rechazada' };
var PP_TIPO_DOCUMENTO = { CERTIFICADO_PROPIEDAD: 'Certificado de propiedad', PODER_NOTARIAL: 'Poder notarial',
  ITC: 'Certificado de arqueo (ITC)', SMC: 'Gestión de la seguridad (SMC)' };
var PP_ROL = { AGENTE_NAVIERO: 'Agente naviero', FUNCIONARIO_DGMM: 'DGMM', AUDITOR: 'Auditor',
  ADMINISTRADOR: 'Administrador', SISTEMA: 'Sistema' };

/** Estado del trámite de registro (no es nave.estado: CA-05). */
var PP_REGISTRO = {
  SOLICITUD_PRESENTADA: ['Solicitud presentada', 'info'],
  EN_REVISION: ['En revisión', 'info'],
  OBSERVADA: ['Observado', 'aviso'],
  APROBADA: ['Aprobado', 'ok'],
  RECHAZADA: ['Rechazado', 'alto'],
  DESISTIDA: ['Desistido', 'neutro']
};

var PP_ACCION_TRAMITE = {
  PRESENTAR: 'Solicitud de registro presentada', MIGRACION: 'Trámite incorporado al sistema',
  ADMITIR: 'Registro admitido a revisión', OBSERVAR: 'Registro observado', SUBSANAR: 'Observaciones subsanadas',
  APROBAR: 'Registro aprobado', RECHAZAR: 'Registro rechazado', DESISTIR: 'Trámite desistido'
};
var PP_ACCION_PATENTE = {
  CREAR: 'Solicitud de patente creada', DEFINIR_REQUISITO: 'Requisito de patente definido',
  PERMITIR_REUTILIZACION: 'Reutilización de documento autorizada', CONFIRMAR_REQUISITOS: 'Requisitos de patente confirmados',
  ENVIAR: 'Patente enviada a revisión', DEVOLVER: 'Patente devuelta para subsanación',
  APROBAR_EMITIR: 'Patente provisional emitida'
};

var PP_HISTORIAL_VISIBLE = 6;

// ---------------------------------------------------------------
// Reglas puras (se prueban en src/test/js/pasaporte.test.cjs)
// ---------------------------------------------------------------

/** naveId de la dirección: entero positivo; cualquier otra cosa es null. */
function ppIdValido(valor) {
  const texto = valor == null ? '' : String(valor).trim();
  return /^[1-9][0-9]{0,15}$/.test(texto) ? Number(texto) : null;
}

/** CA-02: identificador de presentación. No es IMO ni matrícula oficial. */
function ppIdPresentacion(id) {
  return 'NAV-' + String(id).padStart(6, '0');
}

function ppRotulo(mapa, valor) {
  if (valor == null || valor === '') return 'No registrado';
  return mapa[valor] || String(valor);
}

/** Valor de la ficha técnica: "No registrado" si falta; unidades si aplica. */
function ppValor(valor, unidad) {
  if (valor == null || valor === '') return 'No registrado';
  const numero = typeof valor === 'number' ? valor : (/^-?\d+(\.\d+)?$/.test(String(valor)) ? Number(valor) : null);
  const texto = numero == null ? String(valor)
    : numero.toLocaleString('es-PA', { maximumFractionDigits: 2 });
  return unidad ? texto + ' ' + unidad : texto;
}

/** Año: sin separador de miles. */
function ppAnio(valor) {
  return valor == null || valor === '' ? 'No registrado' : String(valor);
}

/** Estado del registro a partir del estado real del trámite. */
function ppEstadoRegistro(estadoTramite) {
  if (!estadoTramite) return { texto: 'Sin trámite', tono: 'neutro' };
  const [texto, tono] = PP_REGISTRO[estadoTramite] || [String(estadoTramite), 'neutro'];
  return { texto, tono };
}

/**
 * CA-06: estado de la patente provisional con la misma regla del backend.
 * null = no se pudo consultar (no se asume nada positivo).
 */
function ppEstadoPatente(patente) {
  if (!patente) return { texto: 'No disponible', tono: 'neutro', nota: 'No se pudo consultar la patente provisional.' };
  const solicitud = patente.solicitud;
  const motivo = patente.habilitada ? '' : (patente.motivo || 'La nave no cumple las condiciones para solicitarla.');
  if (!solicitud) {
    return patente.habilitada
      ? { texto: 'Sin solicitud', tono: 'neutro', nota: 'La nave puede solicitarla; todavía no hay solicitud.' }
      : { texto: 'No habilitada', tono: 'neutro', nota: motivo };
  }
  let estado;
  switch (solicitud.estado) {
    case 'BORRADOR': estado = { texto: 'En preparación', tono: 'info', nota: '' }; break;
    case 'EN_REVISION': estado = { texto: 'En revisión', tono: 'info', nota: '' }; break;
    case 'SUBSANACION': estado = { texto: 'Requiere subsanación', tono: 'aviso', nota: '' }; break;
    case 'APROBADA':
      estado = patente.emision
        ? { texto: 'Emitida', tono: 'ok', nota: 'Número ' + patente.emision.numero + ' · ' + ppFecha(patente.emision.fecha) }
        // Sin emisión registrada no se dice "emitida".
        : { texto: 'Aprobada', tono: 'info', nota: 'La emisión todavía no aparece registrada.' };
      break;
    default: estado = { texto: String(solicitud.estado), tono: 'neutro', nota: '' };
  }
  if (motivo) estado.nota = [estado.nota, motivo].filter(Boolean).join(' ');
  return estado;
}

/**
 * CA-07: resumen documental del registro. Solo versiones vigentes; los
 * requisitos los decide el servidor. "Faltante" = tipo obligatorio sin
 * documento vigente (no es un estado guardado). No incluye evidencias de
 * la patente.
 */
function ppResumenDocumentos(documentos, requisitos) {
  if (!Array.isArray(documentos)) {
    return { disponible: false, estado: { texto: 'No disponible', tono: 'neutro' } };
  }
  const vigentes = documentos.filter(d => d && d.vigente === true);
  const conteo = { APROBADO: 0, PENDIENTE: 0, OBSERVADO: 0 };
  const porTipo = {};
  vigentes.forEach(d => {
    if (Object.hasOwn(conteo, d.estado)) conteo[d.estado]++;
    porTipo[d.tipo] = d;
  });
  const observados = vigentes.filter(d => d.estado === 'OBSERVADO').map(d => d.tipo);

  if (!Array.isArray(requisitos)) {
    return { disponible: true, requisitos: false, conteo, faltantes: [], observados, revision: [],
      estado: { texto: 'Requisitos no disponibles', tono: 'neutro' } };
  }
  const obligatorios = requisitos.filter(r => r.estado === 'OBLIGATORIO').map(r => r.tipo);
  const revision = requisitos.filter(r => r.estado === 'REQUIERE_REVISION').map(r => r.tipo);
  const faltantes = obligatorios.filter(t => !porTipo[t]);
  const sinAprobar = obligatorios.filter(t => porTipo[t] && porTipo[t].estado !== 'APROBADO');

  let estado;
  if (faltantes.length) estado = { texto: 'Incompleta', tono: 'aviso' };
  else if (observados.length) estado = { texto: 'Con observaciones', tono: 'alto' };
  else if (revision.length) estado = { texto: 'Requisitos por revisar', tono: 'aviso' };
  else if (sinAprobar.length) estado = { texto: 'Pendiente de revisión', tono: 'info' };
  // "Completa" solo si los obligatorios están aprobados y nada queda por revisar.
  else estado = { texto: 'Completa', tono: 'ok' };
  return { disponible: true, requisitos: true, conteo, faltantes, observados, revision, estado };
}

function ppAccionPatente(accion) {
  if (!accion) return 'Movimiento de la patente';
  if (accion.startsWith('REVISAR_')) return 'Evidencia de patente revisada';
  return PP_ACCION_PATENTE[accion] || 'Movimiento de la patente';
}

/**
 * CA-09: historial real del registro y de la patente, sin inventar eventos.
 * Solo fecha, origen, acción y rol: sin nombres ni observaciones.
 */
function ppHistorial(historialTramite, patente) {
  const eventos = [];
  (Array.isArray(historialTramite) ? historialTramite : []).forEach((h, i) => eventos.push({
    fecha: h.fecha, origen: 'Registro', accion: PP_ACCION_TRAMITE[h.accion] || 'Movimiento del registro',
    rol: ppRotulo(PP_ROL, h.rol), orden: i
  }));
  const historialPatente = patente && patente.solicitud && Array.isArray(patente.historial) ? patente.historial : [];
  historialPatente.forEach((h, i) => eventos.push({
    fecha: h.fecha, origen: 'Patente', accion: ppAccionPatente(h.accion), rol: ppRotulo(PP_ROL, h.rol),
    orden: 100000 + i
  }));
  return eventos
    .map(e => ({ ...e, tiempo: Date.parse(e.fecha) }))
    .sort((a, b) => (isNaN(b.tiempo) ? -Infinity : b.tiempo) - (isNaN(a.tiempo) ? -Infinity : a.tiempo)
      || b.orden - a.orden)
    .map(({ tiempo, orden, ...e }) => e);
}

function ppFecha(valor) {
  if (!valor) return 'Sin fecha';
  const fecha = new Date(valor);
  if (isNaN(fecha)) return 'Sin fecha';
  return fecha.toLocaleDateString('es-PA', { day: '2-digit', month: 'short', year: 'numeric' });
}

// ---------------------------------------------------------------
// Presentación (HTML con escapar(): nunca texto del servidor sin escapar)
// ---------------------------------------------------------------
var PP_ICONOS = {
  ok: '<path d="M5 10.5 8.5 14 15 6.5"/>',
  info: '<circle cx="10" cy="10" r="6.5"/><path d="M10 6.5V10l2.2 1.5"/>',
  aviso: '<path d="M10 5.5v5.5M10 14v.1"/>',
  alto: '<path d="M6.5 6.5l7 7M13.5 6.5l-7 7"/>',
  neutro: '<path d="M6 10h8"/>'
};

/** Etiqueta de estado: siempre con texto además del color. */
function ppChip(estado) {
  const tono = PP_ICONOS[estado.tono] ? estado.tono : 'neutro';
  return '<span class="pp-chip" data-tono="' + tono + '"><svg viewBox="0 0 20 20" aria-hidden="true" focusable="false" '
    + 'fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">'
    + PP_ICONOS[tono] + '</svg>' + escapar(estado.texto) + '</span>';
}

function ppFilaFicha(nombre, valor) {
  const falta = valor === 'No registrado';
  return '<div><dt>' + escapar(nombre) + '</dt><dd' + (falta ? ' class="pp-falta"' : '') + '>' + escapar(valor) + '</dd></div>';
}

function ppHtmlFicha(nave) {
  return [
    ['Tipo de nave', ppRotulo(PP_TIPO_NAVE, nave.tipo)],
    ['Servicio', ppRotulo(PP_SERVICIO, nave.servicio)],
    ['Estado de la nave', ppRotulo(PP_ESTADO_NAVE, nave.estado)],
    ['Arqueo bruto (GT)', ppValor(nave.tonelajeBruto)],
    ['Arqueo neto (NT)', ppValor(nave.tonelajeNeto)],
    ['Eslora (LOA)', ppValor(nave.eslora, 'm')],
    ['Manga', ppValor(nave.manga, 'm')],
    ['Puntal', ppValor(nave.puntal, 'm')],
    ['Año de construcción', ppAnio(nave.anioConstruccion)],
    ['Lugar de construcción', ppValor(nave.lugarConstruccion)],
    ['Material del casco', ppValor(nave.materialCasco)],
    ['Propulsión', ppValor(nave.tipoPropulsion)],
    ['Potencia', ppValor(nave.potenciaKw, 'kW')]
  ].map(([n, v]) => ppFilaFicha(n, v)).join('');
}

function ppListaTipos(titulo, tipos) {
  if (!tipos.length) return '';
  return '<p class="pp-lista-titulo">' + escapar(titulo) + '</p><ul class="pp-lista">'
    + tipos.map(t => '<li>' + escapar(ppRotulo(PP_TIPO_DOCUMENTO, t)) + '</li>').join('') + '</ul>';
}

function ppHtmlDocumentos(resumen, naveId) {
  const enlace = '<a class="pp-boton pp-boton--secundario" href="/expediente.html?naveId=' + encodeURIComponent(naveId)
    + '#seccion-documentos">Ver documentos</a>';
  if (!resumen.disponible) {
    return '<p class="pp-no-disponible">No disponible: no se pudo consultar la documentación.</p>' + enlace;
  }
  const c = resumen.conteo;
  return '<div class="pp-docs">'
    + '<div class="pp-docs__general"><span class="pp-docs__rotulo">Estado general</span>' + ppChip(resumen.estado) + '</div>'
    + '<dl class="pp-docs__conteo">'
    + '<div><dt>Aprobados</dt><dd class="pp-cifra">' + c.APROBADO + '</dd></div>'
    + '<div><dt>Pendientes</dt><dd class="pp-cifra">' + c.PENDIENTE + '</dd></div>'
    + '<div><dt>Observados</dt><dd class="pp-cifra">' + c.OBSERVADO + '</dd></div>'
    + '</dl></div>'
    + (resumen.requisitos ? '' : '<p class="pp-pista">No se pudieron consultar los requisitos; el estado general no se calcula.</p>')
    + ppListaTipos('Faltan (obligatorios sin documento vigente):', resumen.faltantes)
    + ppListaTipos('Observados:', resumen.observados)
    + ppListaTipos('Requieren revisión de aplicabilidad:', resumen.revision)
    + '<p class="pp-pista">Solo versiones vigentes del registro; las evidencias de la patente se ven en su módulo.</p>'
    + enlace;
}

function ppHtmlHistorial(eventos, disponible) {
  if (!eventos.length) {
    return disponible
      ? '<p class="pp-pista">Sin movimientos registrados.</p>'
      : '<p class="pp-no-disponible">No disponible: no se pudo consultar el historial.</p>';
  }
  const items = eventos.map((e, i) =>
    '<li class="pp-evento' + (i >= PP_HISTORIAL_VISIBLE ? ' pp-evento--extra' : '') + '" data-origen="'
      + (e.origen === 'Patente' ? 'patente' : 'registro') + '">'
    + '<span class="pp-evento__punto" aria-hidden="true"></span>'
    + '<div class="pp-evento__texto"><b>' + escapar(e.accion) + '</b>'
    + '<span>' + escapar(ppFecha(e.fecha)) + ' · ' + escapar(e.rol) + '</span></div>'
    + '<span class="pp-evento__origen">' + escapar(e.origen) + '</span></li>').join('');
  const extra = eventos.length > PP_HISTORIAL_VISIBLE
    ? '<button type="button" class="pp-boton pp-boton--secundario" id="pp-ver-historial" aria-expanded="false" '
      + 'aria-controls="pp-lista-historial">Ver historial completo (' + eventos.length + ')</button>'
    : '';
  return (disponible ? '' : '<p class="pp-no-disponible">Parte del historial no está disponible.</p>')
    + '<ol class="pp-historial" id="pp-lista-historial">' + items + '</ol>' + extra;
}

function ppHtmlPersonas(propietarios, agente) {
  let html = '<dl class="pp-personas">';
  if (!propietarios.ok) html += ppFilaFicha('Propietario', 'No disponible');
  else if (!propietarios.datos || !propietarios.datos.length) html += ppFilaFicha('Propietario', 'No registrado');
  else propietarios.datos.forEach(p => { html += ppFilaFicha('Propietario', p.nombre || 'No registrado'); });
  // Solo el nombre: sin identificación, domicilio, correo, teléfono ni poderes.
  if (agente.ok && agente.datos) html += ppFilaFicha('Agente residente', agente.datos.nombre || 'No registrado');
  else if (agente.estado === 404) html += ppFilaFicha('Agente residente', 'Sin agente residente designado');
  else html += ppFilaFicha('Agente residente', 'No disponible');
  return html + '</dl>';
}

// ---------------------------------------------------------------
// Carga
// ---------------------------------------------------------------
async function ppTraer(ruta) {
  try { return await api(ruta); }
  catch (e) { return { ok: false, estado: 0, datos: null }; }   // sin conexión: la sección queda "No disponible"
}

function ppError(texto) {
  $('pp-contenido').classList.add('oculto');
  $('pasaporte').setAttribute('aria-busy', 'false');
  mostrar($('pp-estado'), 'ocupado', texto);
}

function ppAjustarSecciones() {
  // Escritorio: secciones abiertas. Móvil: desplegables cerradas (CA-14).
  const abierto = !window.matchMedia || window.matchMedia('(min-width: 768px)').matches;
  document.querySelectorAll('.pp-seccion').forEach(d => { d.open = abierto; });
}

async function cargarPasaporte() {
  const naveId = ppIdValido(parametro('naveId'));
  $('pasaporte').setAttribute('aria-busy', 'true');
  $('pp-contenido').classList.add('oculto');
  mostrar($('pp-estado'), 'neutro', 'Cargando el pasaporte de la nave…');
  if (!naveId) { ppError('El enlace no indica una nave válida.'); return; }
  $('pp-volver').href = '/expediente.html?naveId=' + encodeURIComponent(naveId);

  let sesion;
  try { sesion = await api('/api/auth/sesion'); }
  catch (e) { ppError('No se pudo conectar con el servidor. Revise su conexión e intente nuevamente.'); return; }
  if (!sesion.ok || !sesion.datos || !sesion.datos.autenticado) { location.href = '/login.html?expirada=1'; return; }
  const rol = sesion.datos.rol;
  if (!PP_ROLES_LECTURA.includes(rol)) { ppError('Su rol no puede consultar el pasaporte digital.'); return; }

  // La nave se consulta primero: si no autoriza, no se pide ni se muestra nada más.
  const nave = await ppTraer('/api/naves/' + encodeURIComponent(naveId));
  if (!nave.ok || !nave.datos) {
    ppError(nave.estado === 403 ? 'Esta nave no está disponible para su cuenta.'
      : nave.estado === 404 ? 'No se encontró la nave indicada.'
      : nave.estado === 0 ? 'No se pudo conectar con el servidor. Revise su conexión e intente nuevamente.'
      : 'No se pudo consultar la nave. Intente nuevamente.');
    return;
  }

  const base = '/api/naves/' + encodeURIComponent(naveId);
  const esAgente = rol === 'AGENTE_NAVIERO';
  const [tramite, historial, documentos, requisitos, patente, propietarios, agente] = await Promise.all([
    ppTraer(base + '/tramite'),
    ppTraer(base + '/tramite/historial'),
    ppTraer(base + '/documentos'),
    ppTraer(base + '/documentos/requisitos'),
    ppTraer(base + '/patente-provisional'),
    esAgente ? ppTraer(base + '/propietarios') : null,
    esAgente ? ppTraer(base + '/agente-residente') : null
  ]);

  pintarPasaporte({
    naveId, rol, nave: nave.datos,
    // Si /tramite falla, se usa el estado real que trae la nave (no se asume "aprobado").
    estadoTramite: tramite.ok && tramite.datos ? tramite.datos.estado : nave.datos.estadoTramite,
    historial: historial.ok ? historial.datos : null,
    documentos: documentos.ok ? documentos.datos : null,
    requisitos: requisitos.ok ? requisitos.datos : null,
    patente: patente.ok ? patente.datos : null,
    propietarios, agente
  });
}

function pintarPasaporte(d) {
  const n = d.nave;
  document.title = 'Pasaporte digital: ' + n.nombre + ' — Navecitas';
  $('pp-nombre').textContent = n.nombre;
  $('pp-id').textContent = ppIdPresentacion(n.id);
  $('pp-tipo').textContent = ppRotulo(PP_TIPO_NAVE, n.tipo);
  $('pp-servicio').textContent = ppRotulo(PP_SERVICIO, n.servicio);

  const registro = ppEstadoRegistro(d.estadoTramite);
  $('pp-chip-registro').innerHTML = ppChip({ texto: d.estadoTramite === 'APROBADA' ? 'Registro aprobado'
    : 'Registro: ' + registro.texto.toLowerCase(), tono: registro.tono });
  $('pp-registro-estado').innerHTML = ppChip(registro);
  $('pp-registro-nota').textContent = 'Estado del trámite de abanderamiento. Estado de la nave: '
    + ppRotulo(PP_ESTADO_NAVE, n.estado) + '.';

  const patente = ppEstadoPatente(d.patente);
  $('pp-patente-estado').innerHTML = ppChip(patente);
  $('pp-patente-nota').textContent = patente.nota || '';
  $('pp-ver-patente').href = '/patente-provisional.html?naveId=' + encodeURIComponent(d.naveId);

  $('pp-ficha').innerHTML = ppHtmlFicha(n);
  $('pp-documentos').innerHTML = ppHtmlDocumentos(ppResumenDocumentos(d.documentos, d.requisitos), d.naveId);
  $('pp-historial').innerHTML = ppHtmlHistorial(ppHistorial(d.historial, d.patente),
    d.historial !== null);

  const seccionPersonas = $('pp-seccion-propietarios');
  if (d.rol === 'AGENTE_NAVIERO' && d.propietarios && d.agente) {
    $('pp-personas').innerHTML = ppHtmlPersonas(d.propietarios, d.agente);
    seccionPersonas.hidden = false;
  } else {
    // CA-10: la DGMM y el auditor no ven propietarios ni agente.
    $('pp-personas').innerHTML = '';
    seccionPersonas.hidden = true;
  }

  const ver = $('pp-ver-historial');
  if (ver) ver.addEventListener('click', () => {
    const abrir = ver.getAttribute('aria-expanded') !== 'true';
    $('pp-lista-historial').classList.toggle('pp-historial--completo', abrir);
    ver.setAttribute('aria-expanded', String(abrir));
    ver.textContent = abrir ? 'Ver menos' : 'Ver historial completo (' + $('pp-lista-historial').children.length + ')';
  });

  ppAjustarSecciones();
  ocultar($('pp-estado'));
  $('pp-contenido').classList.remove('oculto');
  $('pasaporte').setAttribute('aria-busy', 'false');
}

// Solo arranca en la página real (las pruebas cargan este archivo sin DOM).
if (typeof document !== 'undefined' && typeof document.getElementById === 'function' && document.getElementById('pasaporte')) {
  pintarSesion();
  cargarPasaporte();
  // CA-03: al volver con "atrás" el navegador puede restaurar la página; se vuelve a consultar.
  window.addEventListener('pageshow', e => { if (e.persisted) cargarPasaporte(); });
  if (window.matchMedia) {
    const consulta = window.matchMedia('(min-width: 768px)');
    if (consulta.addEventListener) consulta.addEventListener('change', ppAjustarSecciones);
  }
}
