# Diseño HU-27 · Navecitas ID (pasaporte digital marítimo)

## 1. Alcance

Vista de consulta, sin escritura. No hay migración Flyway, ni endpoint nuevo,
ni cambios de permisos en el backend. El único cambio Java es la regla de la
página en `SecurityConfig`:

```java
.requestMatchers("/pasaporte.html").hasAnyRole("AGENTE_NAVIERO", "FUNCIONARIO_DGMM", "AUDITOR")
```

La regla de la página no reemplaza la protección de los datos: cada API sigue
decidiendo (`exigirLectura` / `exigirPropia` / reglas de la patente).

## 2. Archivos

| Archivo | Qué hace |
|---------|----------|
| `static/pasaporte.html` | Estructura de la pantalla (encabezado y pie iguales al resto). |
| `static/css/pasaporte.css` | Estilos encapsulados con prefijo `pp-`; no afecta otras pantallas. Se carga después de `app.css`, `sereno.css`, `responsive.css` y `navegacion.css`. |
| `static/js/pasaporte.js` | Reglas puras (`pp*`) y carga/pintado. |
| `static/expediente.html` + `js/expediente.js` | Tarjeta `#tarjeta-pasaporte` entre `#tarjeta-nave` y `#seccion-propietarios`. Se muestra en `cargarNave()` solo si la nave respondió OK; `bloquearTodo()` la oculta. |
| `src/test/js/pasaporte.test.cjs` | Pruebas de reglas y de la carga con API simulada. |
| `src/test/java/.../nave/PasaporteWebTest.java` | Acceso a la página por rol. |

## 3. Fuentes de datos (API existentes)

| Sección | API | Quién la consulta |
|---------|-----|-------------------|
| Sesión y rol | `GET /api/auth/sesion` | Todos |
| Identidad y ficha | `GET /api/naves/{id}` | Todos (primero, y si falla no se sigue) |
| Registro | `GET /api/naves/{id}/tramite` (respaldo: `nave.estadoTramite`) | Todos |
| Historial | `GET …/tramite/historial` + `historial` de `GET …/patente-provisional` | Todos |
| Documentación | `GET …/documentos` + `GET …/documentos/requisitos` | Todos |
| Patente | `GET …/patente-provisional` | Todos |
| Propietario / agente | `GET …/propietarios`, `GET …/agente-residente` | **Solo el agente**. DGMM y auditor no las llaman. |

## 4. Secuencia de carga

1. `naveId` debe ser entero positivo (`/^[1-9][0-9]{0,15}$/`); si no, mensaje y
   ninguna consulta.
2. Sesión: sin sesión → login; rol fuera de agente/DGMM/auditor → mensaje.
3. `GET /api/naves/{id}`: 403 «no está disponible para su cuenta», 404 «no se
   encontró», sin red «no se pudo conectar». No se muestra ningún dato.
4. El resto en paralelo. Cada sección maneja su propio fallo con
   «No disponible»; una falla no tumba la página.
5. Todo texto del servidor va por `textContent` o `escapar()`.
6. Nada se guarda en `localStorage`/`sessionStorage`. Si el navegador
   restaura la página desde caché (`pageshow.persisted`), se vuelve a consultar.

## 5. Reglas

- **Identificador:** `NAV-` + id con 6 dígitos (`NAV-000007`). Es de
  presentación; no es IMO ni matrícula.
- **Registro:** sale de `tramite.estado` (SOLICITUD_PRESENTADA, EN_REVISION,
  OBSERVADA, APROBADA, RECHAZADA, DESISTIDA). El estado de la nave
  (`nave.estado`) se muestra aparte como nota.
- **Patente:**
  - sin solicitud y no habilitada → «No habilitada» + `motivo`;
  - sin solicitud y habilitada → «Sin solicitud»;
  - BORRADOR «En preparación», EN_REVISION «En revisión», SUBSANACION
    «Requiere subsanación»;
  - APROBADA con `emision` → «Emitida» + número y fecha; sin `emision`
    → «Aprobada», nunca «Emitida»;
  - fallo de la API → «No disponible».
- **Documentación:** solo `vigente = true`. Conteo por APROBADO, PENDIENTE y
  OBSERVADO. Faltante = tipo OBLIGATORIO sin documento vigente (no es un estado
  guardado). Estado general, en este orden: Incompleta → Con observaciones →
  Requisitos por revisar (REQUIERE_REVISION) → Pendiente de revisión →
  Completa. Sin requisitos no se calcula «Completa». Las evidencias de la
  patente no se cuentan.
- **Historial:** une trámite y patente (esta solo si hay solicitud), ordena del
  más reciente al más antiguo y muestra fecha, acción traducida, rol y origen.
  No muestra nombres, correos ni observaciones. Muestra 6 y el botón
  «Ver historial completo (N)».
- **Propietario y agente residente:** solo nombres y solo para el agente dueño.
  Nunca identificación, domicilio, correo, teléfono ni poderes. Sin agente
  (404) → «Sin agente residente designado».
- **Aviso académico** siempre visible en la tarjeta de identidad y en el pie.

## 6. Diseño visual

- Colores del sistema: `#134C57`, `#167884`, `#125E69`; letra
  `var(--font-main)` (Nunito).
- Estados con texto + icono, nunca solo color (tonos ok, info, aviso, alto,
  neutro).
- Escritorio (≥1101 px): identidad ancha + registro + patente; debajo, dos
  columnas (ficha y documentación | propietario/agente e historial).
- Tableta (768–1100 px): identidad a todo el ancho; registro y patente lado a
  lado; dos columnas de secciones.
- Móvil (≤767 px): una columna; las secciones son `<details>` cerradas al
  abrir; botones a todo el ancho y de al menos 44 px de alto.
- Verificado a 1440, 1024, 768, 390 y 320 px sin desplazamiento horizontal.

## 7. Criterios de aceptación cubiertos

CA-01 acceso desde el expediente · CA-02 identificador · CA-03 volver al mismo
expediente · CA-05 registro ≠ estado de nave · CA-06 patente sin «emitida»
falsa · CA-07 documentación vigente · CA-09 historial sin datos privados ·
CA-10 DGMM/auditor sin propietarios · CA-12 fallos parciales · CA-14 diseño
adaptable · aviso académico permanente. Detalle de pruebas en
[LEEME-HU27.md](LEEME-HU27.md).
