# Probar HU-27 · Navecitas ID (pasaporte digital marítimo)

Pantalla de **solo lectura** que resume una nave en un solo lugar: identidad,
registro, patente provisional, ficha técnica, documentación, propietario/agente
(solo el agente dueño) e historial. No crea ni cambia datos y no tiene API
propia: usa las API que ya existen. Siempre muestra «Información de carácter
académico. Sin validez oficial.»

Diseño y reglas: [DISENO-HU27.md](DISENO-HU27.md).

## Cómo llegar

1. Inicie sesión como agente (`agente@navesitas.pa`) y abra **Mis naves** →
   una nave → **Abrir expediente**.
2. En el expediente, debajo de la ficha de la nave (antes de *Propietarios*),
   está la tarjeta **Navecitas ID · Pasaporte digital** con el botón
   **Ver pasaporte digital**.
3. Se abre `/pasaporte.html?naveId=ID`. Arriba a la izquierda,
   **Volver al expediente** regresa a la misma nave.

## Casos a probar (TS_HU27)

| # | Rol / dato | Resultado esperado |
|---|------------|--------------------|
| 1 | Agente dueño | Ve todas las secciones, incluido *Propietario y agente residente* (solo nombres). |
| 2 | DGMM (`revisor@navesitas.pa`) | Ve la nave, sin la sección de propietario/agente. |
| 3 | Auditor (`auditor@navesitas.pa`) | Igual que DGMM; nada se puede editar. |
| 4 | Agente ajeno (`/pasaporte.html?naveId=` de otra nave) | «Esta nave no está disponible para su cuenta.» Sin datos. |
| 5 | Administrador | La página responde 403. |
| 6 | Sin sesión | Redirige al login. |
| 7 | `naveId=abc`, `0`, `-1` | «El enlace no indica una nave válida.» No consulta nada. |
| 8 | Nave inexistente | «No se encontró la nave indicada.» |
| 9 | Identificador | `NAV-` + 6 dígitos (nave 7 → `NAV-000007`). No es IMO ni matrícula. |
| 10 | Registro | Usa el estado del **trámite** (Aprobado, Observado, …), separado del estado de la nave. |
| 11 | Patente sin solicitud | «Sin solicitud» o «No habilitada» con el motivo del servidor. |
| 12 | Patente BORRADOR / EN_REVISION / SUBSANACION | «En preparación» / «En revisión» / «Requiere subsanación». |
| 13 | Patente APROBADA con emisión | «Emitida» con número y fecha. Sin emisión **nunca** dice «Emitida». |
| 14 | Documentos | Cuenta solo versiones vigentes; lista faltantes (obligatorios sin vigente), observados y requisitos por revisar. «Completa» solo si todo obligatorio está aprobado. |
| 15 | Historial | Registro + patente juntos, del más reciente al más antiguo; muestra 6 y el botón **Ver historial completo (N)**. Sin nombres ni observaciones. |
| 16 | Datos sin registrar | Se ven como «No registrado». |
| 17 | Falla una API (p. ej. detener la red en DevTools tras cargar la nave) | Esa sección dice «No disponible»; las demás se muestran. |
| 18 | Móvil (390 px y 320 px) | Una columna; secciones desplegables cerradas; sin desplazamiento horizontal. |
| 19 | Escritorio (1440 / 1024 / 768) | Identidad + registro + patente arriba; dos columnas debajo. |
| 20 | Botón atrás del navegador | Vuelve a consultar los datos (no muestra datos viejos). |

Use perfiles separados o InPrivate para tener sesiones de varios roles a la vez.

## Pruebas automáticas

- JavaScript: `node --test src/test/js/*.test.cjs`, incluido
  `pasaporte.test.cjs` (reglas, permisos por rol, fallos parciales, escape).
- Java: `mvnw.cmd verify`, incluido `PasaporteWebTest` (agente, DGMM y
  auditor 200; administrador 403; sin sesión → login). Configure una base
  PostgreSQL temporal con `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`
  y `SPRING_DATASOURCE_PASSWORD`. No cambie `.env` ni `application.properties`.

Capturas de referencia (API simulada): `qa/evidencias/sprint-10/hu-27/`.
