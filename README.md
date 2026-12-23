# SGCPuimovil

Aplicación Android Kotlin del Sistema de Gestión Comercial Porcino. Consume la misma API que la web. Sprint 1: acceso online y renovación de sesión. Sprint 3: descarga de entregas asignadas, captura de la recepción sin conexión y sincronización. **Sprint 6: una sola app en Jetpack Compose para todos los perfiles** (clientes, personal y repartidores).

## Equipo

- Dario Haziel Tambo Parra
- Angel Sebastian Eguez Mur
- Sofia Cuellar Roca
- Victor Manuel Manrique Arancivia

## Requisitos y compilación

- JDK completo 21 (no un runtime reducido sin `jlink`).
- Android SDK Platform 36 y Build Tools 36.0.0.
- Gradle Wrapper 9.1.0 incluido; Android Gradle Plugin 9.0.1 con Kotlin integrado.
- Android 8.0/API 26 o superior. `targetSdk` y `compileSdk` 36 son decisiones técnicas de esta implementación, no versiones exigidas por el docente.

Configura el SDK desde Android Studio o con `sdk.dir` en `local.properties`, archivo excluido de Git.

```bash
./gradlew assembleDebug testDebugUnitTest --no-daemon --max-workers=1
```

Windows: `gradlew.bat assembleDebug testDebugUnitTest`. APK: `app/build/outputs/apk/debug/app-debug.apk`.

La configuración limita Gradle a un trabajador y 768 MB de heap; evita ejecutar un emulador pesado en la laptop de 4 GB. Usa un teléfono físico si está disponible.

## Conectar con la API

El repartidor no escribe la dirección del servidor: la pantalla de acceso solo pide usuario y contraseña. La dirección se fija al compilar el APK, con la URL base terminada en `/api/v1/`:

```bash
./gradlew assembleDebug -PSGCP_API_URL=http://IP_DEL_EQUIPO_API:5081/api/v1/
```

- Sin `-PSGCP_API_URL`, el APK apunta al emulador: `http://10.0.2.2:5081/api/v1/` (la API en el equipo anfitrión).
- Teléfono físico en la misma red: `http://IP_DEL_EQUIPO_API:5081/api/v1/`; la API debe escuchar en esa interfaz y el firewall permitir la conexión.
- Servidor desplegado: dirección HTTPS con certificado válido. El teléfono no acepta certificados autofirmados.

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. Para cambiar de servidor se compila e instala otro APK.

El APK debug permite HTTP para pruebas en red local. Release solo permite HTTPS. No desactivar la validación de certificados.

## Funciones

- Acceso contra `POST auth/login` con cualquier cuenta del sistema. Desde v6.1.0 lo que ve cada cuenta depende de sus permisos (sección «Sprint 6»). Hasta v5.1.24 la app era solo para el repartidor (permiso `entregas.repartir`).
- Token cifrado mediante AES-GCM y clave de Android Keystore; no se guarda la contraseña.
- Verificación de sesión mediante `GET auth/yo`; sesión vencida requiere nuevo acceso.
- Cierre mediante API, sin borrar almacenamiento de otras funciones.
- Estado «No hay reparto descargado» mientras no se descarguen entregas. No simula asignaciones.
- Mensajes de error de conexión y reintento.

No requiere acceso a la base de datos desde el teléfono: todo pasa por la API.

## Sprint 3 · Captura sin conexión y sincronización (S3-P2)

Contrato consumido, tal como está en el README de SGCPapi:

| Endpoint | Uso en la app |
|---|---|
| `GET mis-entregas` | Descarga solo las entregas DESPACHADAS a domicilio del responsable autenticado. Sin descargar no hay nada que capturar |
| `POST recepciones/sincronizar` | Envía cada captura con clave única, versión base, autor, fecha real UTC, peso con unidad, conformidad, receptor, observación y de 1 a 3 fotos JPEG |
| `GET recepciones/{id}` | Consulta si un conflicto ya fue aplicado o descartado por una persona en la web |
| `POST rutas/{id}/finalizar` | Solo se ofrece cuando la ruta no tiene capturas sin enviar en el teléfono |

**Room (RNF-01).** `BaseLocal` guarda las entregas descargadas, las capturas y la ruta de cada evidencia. Las fotos van a `files/evidencias`, almacenamiento privado de la app, nunca a la galería (RNF-03); se reducen a JPEG de hasta 500 KiB. La captura local no cambia la entrega, el inventario ni la deuda: el servidor decide. La pantalla muestra cuántas capturas faltan enviar, el último envío y los conflictos, y avisa que lo no enviado se pierde si se borra la app o se pierde el teléfono.

**Command.** `ComandoEnvio` / `ComandoRecepcion` son la orden; `ColaRecepciones` el invocador; `ClienteRecepcionAPI` el receptor; `AlmacenPendientes` la persistencia. La cola envía una captura por solicitud, en el orden en que se capturaron, y se detiene si no hay red para conservar el orden. El cuerpo se arma siempre igual desde lo guardado, así que el reintento manda la misma clave y el mismo contenido.

**State.** `EstadoEnvio` con `Pendiente`, `Enviando`, `Confirmada`, `Conflicto` y `Descartada`, según el diagrama `16_OperacionPendiente_Estados`. «Ya existe» es éxito. Sin red, 409 o error 5xx vuelven a Pendiente. Un conflicto no se reenvía: sale a Confirmada o Descartada solo cuando una persona lo resuelve en el servidor. Un rechazo por regla (por ejemplo `EVIDENCIA_INVALIDA`) queda en Conflicto con el motivo, sin bloquear las demás capturas. ENTREGADA u OBSERVADA solo se muestran con la captura Confirmada: no hay forma de llegar a entregada sin sincronizar.

**Sincronización.** Con la app abierta: al guardar una captura, al recuperar la red o con «Sincronizar ahora». No hay envío en segundo plano con la app cerrada. Requiere sesión válida; sin señal se puede abrir la app y capturar lo ya descargado aunque la sesión haya vencido.

Pruebas unitarias (27): transiciones válidas e inválidas del State, orden de la cola, reintento sin duplicar, conflicto que no se reenvía, rechazo que no bloquea, sesión vencida, Room real con Robolectric (la captura sobrevive al cierre) y formato de peso y fechas.

Prueba manual del 14 de noviembre de 2026 en un TECNO CK7n con Android 14, contra la API local y MySQL 8.0, sin cable. Se descargaron las entregas con wifi, se cortó toda la señal (modo avión y wifi apagado) y se capturaron tres recepciones: dos conformes y una con observación. La app se cerró y se reabrió, y las tres seguían pendientes. Al volver el wifi se enviaron solas y en orden. En MySQL quedaron tres recepciones con tres claves distintas, una foto cada una, las dos conformes en ENTREGADA y la observada en OBSERVADA, con la fecha real y la de sincronización separadas.

Lo que no cubren las pruebas automáticas y se prueba a mano: modo avión real en el teléfono. Con el cable USB y `adb reverse` el teléfono sigue llegando a la API aunque esté en modo avión, así que esa prueba se hace sin el puente USB.

La ejecución y prueba de acceso en un dispositivo debe documentarse por separado de la compilación del APK. Un build correcto no demuestra el funcionamiento en un teléfono físico.

## Sprint 5 · Interfaz y funciones de apoyo al reparto (S5-P2)

**Diseño.** La app usa los mismos colores y el mismo logo que la web (`SGCPuiweb`, `site.css` e `images/sgcp-logo.png`), para que las dos interfaces se vean como un solo sistema:
- cabecera verde con el logo;
- tarjetas con una franja de color según el estado;
- etiquetas de estado. ENTREGADA va en verde y OBSERVADA en arcilla: distintas, pero ninguna como error. Solo el conflicto va en rojo, porque espera revisión;
- un resumen con cifras («sin enviar» y «en conflicto»);
- botones con respuesta al toque.

La app ahora tiene **ícono propio** (adaptativo desde Android 8), generado del mismo logo. Los colores y las reglas de presentación están en `Interfaz.kt`, separados de las pantallas para poder probarlos sin Android.

**Funciones nuevas:**
- **Indicador «Con señal / Sin señal»** en la cabecera. Sigue a la red en vivo, para que el repartidor sepa si lo que guarda se va a enviar.
- **Selector de fecha y hora** y botón **«Ahora»** en el formulario de recepción. El selector no deja elegir días futuros, y se puede seguir escribiendo a mano en `dd/mm/aaaa hh:mm`.
- **Unidad y resultado como botones lado a lado** (kg / g y Conforme / Con observaciones). Con observaciones, el campo pasa a ser obligatorio.
- **Miniaturas de las fotos** de evidencia. Tocar una pregunta si se quita.
- **«Llamar» y «Ver en mapa»** en cada entrega. Abren el marcador y la app de mapas del teléfono; no necesitan permisos nuevos.
- **«Capturas del teléfono»**: lista de cada captura guardada con su estado, receptor, peso, fotos y hora de captura.
- **El borrador sobrevive a la cámara.** Si Android cierra la app mientras la cámara está abierta (pasa en teléfonos con poca memoria), al volver se recuperan lo escrito y las fotos.
- **«Atrás» en el formulario** vuelve a la lista y pregunta antes de descartar, en lugar de cerrar la app. Usa `OnBackInvokedCallback` en Android 13 o más.
- **El teclado no tapa el formulario**: la pantalla se ajusta a la altura del teclado.
- **Indicador de carga** mientras se comprueba la sesión, y el acceso solo con usuario y contraseña (desde v5.1.10 la dirección del servidor viene en el APK).

Pruebas unitarias: **34** (27 anteriores y 7 nuevas en `InterfazTest`). Cubren el tono de cada estado, los enlaces de llamada y mapa, y la fecha del selector convertida a UTC.

Prueba manual del 23 de noviembre de 2026 en el emulador Pixel 3a (Android 17), con cámara emulada, contra la API local y MySQL 8.0:
1. Con el modo avión real (`cmd connectivity airplane-mode`), el indicador pasó a «Sin señal» en menos de un segundo.
2. Se registró una recepción con observaciones y una foto, que quedó pendiente con el aviso de que solo está en el teléfono.
3. Al volver la red se sincronizó sola y quedó OBSERVADA en el servidor.
4. En otra captura se cerró la app a la fuerza (`am kill`) con la cámara abierta. Al volver seguían lo escrito y las dos fotos. Se quitó una foto tocándola y se guardó: quedó ENTREGADA.
5. En el servidor quedó una recepción por captura, sin duplicados, con la fecha real y la de sincronización separadas.

## Sprint 6 · Una app para todos los perfiles (v6.1.0)

La app pasó de vistas armadas a mano a **Jetpack Compose** (Material 3), con los mismos colores y el mismo logo de la web. Sirve a todas las cuentas: lo que aparece lo deciden los permisos que manda la API, igual que el menú de la web (`Perfiles.kt`). Necesita la **API v6.1.17**.

**Por qué es más fácil de recorrer que la web:**
- **Barra inferior fija.** Cada pestaña guarda su propio historial: cambiar de pestaña y volver no pierde dónde estabas, y tocar la pestaña activa vuelve a su inicio.
- **Inicio con lo urgente.** Arriba, las cifras del día. Debajo, «Necesita tu atención», con cuántos casos hay de cada cosa: mensajes por mandar, clientes que esperan respuesta, solicitudes por revisar, cobros vencidos, stock bajo y lo que falta producir. Un toque lleva a la lista.
- **Buscador único.** Busca pedidos (también por código de seguimiento), cotizaciones, clientes, productos y lotes en una sola caja, según el perfil.
- **Todo enlazado.**
  - Del pedido se va al cliente y a la cotización.
  - Del cliente, a sus pedidos.
  - De «Cómo va tu negocio», al producto o al cliente.
  - Desde cualquier cliente se puede llamar, escribir por WhatsApp o ver el mapa.
- **Filtros de un toque** en lugar de formularios, deslizar hacia abajo para actualizar y mensajes claros sin conexión con «Intentar de nuevo».

**Pestañas por perfil:**

| Perfil | Pestañas | Secciones principales |
|---|---|---|
| Comprador | Tienda, Mi selección, Mis pedidos, Cuenta | Tienda con fotos y ofertas; selección con cupón; cotizaciones (aceptar, rechazar, cancelar); pedidos con seguimiento; avísame; atención |
| Ventas y administración | Inicio, Buscar, Secciones, Cuenta | Por avisar (WhatsApp), atención a clientes, lo que esperan, clientes, cotizaciones, pedidos, entregas, por cobrar, notas, cómo va tu negocio |
| Finanzas | Inicio, Buscar, Secciones, Cuenta | Por cobrar con recordatorio por WhatsApp, notas de venta, cómo va tu negocio |
| Almacén y producción | Inicio, Buscar, Secciones, Cuenta | Stock bajo, existencias por lote y cámara, por producir con sus pedidos |
| Repartidor | Reparto, Buscar, Cuenta | El reparto sin señal del Sprint 3, igual que antes |
| Sin cuenta | Tienda, Mi selección, Cuenta | Mirar productos y armar la selección; para pedir, entrar o crear la cuenta en la app |

**Mi cuenta** en la app:
- sesiones abiertas, con el dispositivo de cada una (la app se identifica como «App SGCP · Android N»);
- cerrar una sesión o todas las demás;
- cambiar la contraseña;
- para el comprador, activar o quitar las ofertas por WhatsApp.

Eliminar la cuenta queda en la web, donde se explica qué se borra.

**Reparto.** Mismas reglas del Sprint 3 y del Sprint 5, ahora en Compose:
- Room, con las fotos privadas en `files/evidencias`;
- cola Command y estados State;
- se envía solo al volver la red;
- el borrador sobrevive a la cámara;
- «Atrás» pregunta antes de descartar;
- no se puede finalizar la ruta mientras quede algo sin enviar.

La cámara se abre con `ActivityResultContracts.TakePicture`.

**Archivos:**
- `ApiSgcp.kt`: contrato con la API.
- `Perfiles.kt`: qué ve cada perfil, la selección y los formatos.
- `UiApp.kt`: navegación, acceso y registro.
- `UiPersonal.kt`, `UiComprador.kt`, `UiCuenta.kt`, `UiReparto.kt`: pantallas.
- `UiBase.kt`: tema y piezas comunes.

**Dependencias nuevas:**
- Compose BOM 2025.12.01 y Activity Compose 1.12.2 (Google Maven).
- Coil 3.3.0 para las fotos de la tienda (Maven Central).
- El compilador de Compose va con el Kotlin 2.2.10 del Android Gradle Plugin.

**Pruebas:** 59 en total.
- 40 anteriores.
- 11 nuevas en `PerfilesTest`: qué ve cada perfil con los permisos reales de las cuentas de demostración, la selección, un solo descuento (el mayor), los montos y la validación de la recepción.
- 8 recorridos en `VistasAppTest`, que dibujan las pantallas reales con Robolectric contra una API en marcha y guardan capturas. Sin API se omiten. Desde v6.1.1 dos de ellos operan de verdad: `compradorPideCotizacion` toca «Pedir cotización» y comprueba que la API la recibió, y `repartoRegistraYEnvia` llena la pantalla de captura (la foto se deja en el borrador porque Robolectric no tiene cámara), la guarda y espera a que la cola la confirme en la API. Desde v6.1.3 no dependen de cuentas creadas a mano: lo único que se da por hecho es la cuenta `admin` (la que crea la instalación, con su clave en `SGCP_CLAVE_ADMIN`) y el escenario de demostración (`scripts/escenario-demostracion.py` de SGCPapi, con `ventas.demo`, `almacen.demo` y `reparto.demo`). La dueña (`prueba.app.duena`, rol PROPIETARIO) la crea el administrador si no existe; la compradora (`prueba.app.compradora`) se registra sola como cualquier cliente y, si no tiene pedidos, el administrador le arma uno. Si a `reparto.demo` no le queda una entrega despachada (`repartoRegistraYEnvia` gasta una en cada corrida), el administrador prepara y despacha otra; el peso que se escribe es el del pedido, sea cual sea la entrega.

```bash
SGCP_API_PRUEBA=http://127.0.0.1:5181/api/v1/ SGCP_CLAVE_ADMIN='la clave del admin' ./gradlew testDebugUnitTest --tests "*VistasAppTest*"
# capturas en app/build/outputs/roborazzi (o en la carpeta de SGCP_CAPTURAS)
```

Las capturas del 21 de diciembre de 2026 se tomaron así, con el escenario de demostración. En esas pantallas el recorrido encontró dos errores, que se corrigieron:
- la API solo acepta páginas de 10, 20, 50 o 100;
- las existencias vienen paginadas.

Falta la prueba en un teléfono físico.

## Sprint 6 · Mi catálogo, también sin señal (v6.1.2)

La dueña (o quien tenga `catalogo.administrar`) ve **Mi catálogo** en Secciones. Ahí crea productos y cambia nombre, presentación, descripción, precio y fotos **aunque no tenga señal**. Todo se guarda primero en el teléfono y se sube solo cuando vuelve la red, igual que el reparto.

**Reglas para que nada choque** (las mismas en la API v6.1.18):
- **Un precio rige desde que llega al servidor, no desde que se escribió.** Si la dueña sube la costilla a las 10 sin señal y un cliente pide a las 11, el cliente pidió con el precio de antes: el precio nuevo rige desde que se sube (por ejemplo, a la 1). También se puede programar para «mañana a las 6:00».
- **Lo acordado no cambia.** Cotizaciones ya preparadas y pedidos conservan su precio. Si una solicitud sin precio tiene un producto cuyo precio cambió desde que el cliente pidió, Ventas lo ve avisado en la web.
- **Si otra persona cambió lo mismo mientras tanto, no se pisa.** El cambio queda en «Necesitan tu decisión» con los tres valores (antes, lo tuyo, lo de ahora) y quién lo cambió: «Dejar el mío» o «Dejar el de ahora». Si cada uno cambió un campo distinto, se juntan solos.
- **Lo que esperó más de 12 horas se confirma** antes de subirlo («¿Sigue valiendo?»).
- **Nada se aplica dos veces.** Cada cambio lleva su clave única: si la señal se corta justo después de enviarlo, reenviarlo no lo duplica. El producto nuevo lleva el identificador que le puso el teléfono, así su precio y sus fotos se pueden encolar antes de que exista en el servidor. Un código repetido se rechaza y se corrige en el teléfono.
- **Fotos:** se toman con la cámara y quedan privadas en `files/evidencias` hasta subirlas. Quitar una que ya no está cuenta como hecho. Si alguien cambió la portada mientras tanto, se pregunta.
- Aviso si el precio no supera el costo (se confirma con una casilla); la API lo vuelve a revisar.
- Cada producto muestra «Sin subir» o «Revisar», y arriba se ve si hay señal, cuántos cambios faltan subir y cuándo se descargó el catálogo.

**Cómo está hecho:**
- Room pasa a la versión 2 (`MIGRACION_1_2`): tablas `catalogo_productos`, `catalogo_clasificaciones` y `catalogo_cambios`. Las capturas del repartidor se conservan al actualizar.
- `ColaCatalogo.kt`: la cola (`ColaCatalogo`), lo que hace la dueña (`Catalogo`, que junta varias ediciones del mismo producto en un solo cambio con lo del servidor como «antes») y las reglas puras (`ReglasCatalogo`).
- `UiCatalogo.kt`: la lista con las decisiones pendientes y el editor.
- Endpoints: `GET catalogo/sin-senal`, `POST catalogo/cambios`, fotos con `clave` y orden con `portadaBase`.

**Pruebas:** 13 en `CatalogoSinSenalTest` (Room real y un servidor falso con las reglas de la API: el viernes de la costilla, juntar ediciones, choque de precio y «dejar el mío», 12 horas, señal cortada después de aplicar, producto nuevo con foto y código repetido, la foto nunca sube antes que su producto aunque se guarden en el mismo milisegundo, portada cambiada, migración 1 → 2) y el recorrido `duenaCatalogoSinSenal` en `VistasAppTest`, contra la API real: la dueña edita sin señal, Administración cambia un precio desde la web, vuelve la señal, la costilla sube y el otro precio queda para que ella elija.

## Ejecución paso a paso

La aplicación necesita la API accesible por la IP de red, no por `localhost`. La guía completa del equipo está en `SGCPdocumentacion/00_Definicion/Como_ejecutar_el_sistema.md`.

El motor pasó de SQL Server a MySQL el 6 de noviembre de 2026. Qué se cambió, por qué el proveedor de Oracle y no Pomelo, y las tres trampas de MySQL: `SGCPdocumentacion/00_Definicion/Cambio_a_MySQL.md`.

## Control de versiones

Formato `vMAYOR.MENOR.PARCHE`, donde **MAYOR es el número de sprint**:

| Posición | Significado | Ejemplo |
|---|---|---|
| MAYOR | número de sprint. `0` es el trabajo anterior a la primera entrega | `v2.4.0` pertenece al Sprint 2 |
| MENOR | número de parte del reparto: P1, P2, P3 o P4 | `v2.1.0` es la parte 1 del Sprint 2 |
| PARCHE | corrección sobre esa misma parte, sin agregar funcionalidad | `v2.1.1` |

Los cuatro repositorios comparten MAYOR y MENOR, porque el sprint y la parte son los mismos para todos; el PARCHE avanza por separado en cada repositorio.

**La etiqueta de cierre de un sprint es `vN.4.0`**, la versión del commit de P4, que es siempre el último. Desde el Sprint 2 no se crea `vN.0.0`: quedaría por detrás de versiones ya entregadas. El Sprint 1 conserva su `v1.0.0` porque se entregó en un solo bloque.

Cada versión de la tabla tiene su etiqueta en git, así que `git show v1.0.0` muestra el código exacto de esa fila. **La etiqueta se crea después del commit**, nunca antes, o apunta al estado anterior:

```bash
git commit -m "v1.0.0 - Sprint 1"
git tag -a v1.0.0 -m "Sprint 1 entregado"
git push origin main --follow-tags
```

En la columna *Cambio*, los prefijos son fijos para que la tabla se pueda leer de un tirón: `Corrección:`, `Documentación:`, `Infraestructura:`, o nada cuando es funcionalidad nueva. Si el cambio llegó por una rama, la fila termina en `(PR #n)`; la rama en sí no se anota, porque git ya la guarda en el commit de fusión.

Desde `v1.0.0` el prefijo es `v` sin punto, que es la convención y lo que admite una etiqueta de git. Las filas anteriores se conservan como se escribieron.

### Historial

Más reciente arriba.

| Versión | Fecha | Sprint | Cambio | Autor |
|---|---|---|---|---|
| v6.1.4 | 2026-12-22 | 6 | **El pedido muestra lo que se paga**: con una oferta, cupón o fidelización, la ficha del pedido muestra «Total de productos», «Descuentos» y «Total a pagar» (antes solo el total sin descuento, y la oferta ni aparecía). Requiere la API v6.1.19; con una anterior se ve como antes. Prueba nueva en `ContratoYFormatoTest` | Dario Haziel Tambo Parra |
| v6.1.3 | 2026-12-22 | 6 | **Reparto**: al volver a descargar, una entrega cuya recepción ya se confirmó y que ya no está asignada sale del teléfono (antes se quedaba para siempre porque tenía una captura); solo se conservan las que tienen una captura por enviar, enviándose o en conflicto, y la captura confirmada sigue en el historial. **Pruebas de pantalla sin cuentas fijas**: `VistasAppTest` ya no necesita `duena.demo` ni `maria.quispe`; solo la cuenta `admin` y el escenario de demostración. Crea su dueña y su compradora y, si hace falta, prepara y despacha la entrega del repartidor, así se puede correr varias veces seguidas y en cualquier equipo. Prueba nueva en `BaseLocalTest`. | Dario Haziel Tambo Parra |
| v6.1.2 | 2026-12-22 | 6 | **Mi catálogo, también sin señal**: la dueña crea productos y cambia datos, precio y fotos sin conexión; se suben solos al volver la red. Un precio rige desde que se sube; si otra persona cambió lo mismo, ella elige cuál queda; lo que esperó más de 12 horas se confirma; cada cambio lleva clave única. Room versión 2 (`MIGRACION_1_2`). 13 pruebas en `CatalogoSinSenalTest` y el recorrido `duenaCatalogoSinSenal`. Requiere la API v6.1.18 | Dario Haziel Tambo Parra |
| v6.1.1 | 2026-12-22 | 6 | Pruebas con la API real: el repartidor registra la recepción en la pantalla de captura y la cola la envía (la nota de venta sale sola y el seguimiento marca «Entregado»), y el comprador pide la cotización tocando el botón. Una cotización en revisión muestra el precio de referencia de la tienda y el «Total estimado» en vez de Bs 0,00. «6 unidades» en plural. Los avisos (toast) se muestran siempre en el hilo principal. La clave del admin del recorrido se toma de `SGCP_CLAVE_ADMIN` | Dario Haziel Tambo Parra |
| v6.1.0 | 2026-12-21 | 6 | Una sola app en Jetpack Compose para todos los perfiles: inicio con lo urgente, buscador, secciones por permisos, tienda con fotos, selección y cupón, cotizaciones y pedidos con seguimiento, avísame, atención, por avisar por WhatsApp, por cobrar, cómo va tu negocio, stock, existencias, por producir, mi cuenta y el reparto sin señal. Requiere la API v6.1.17 | Dario Haziel Tambo Parra |
| v5.1.24 | 2026-12-01 | 5 | Corrección H-03 de la prueba web: la recepción ya no viene «Conforme» por defecto (hay que elegir el resultado); conforme no admite observación; un peso recibido distinto del despachado impide la conformidad (se registra con observaciones y Ventas o Finanzas la resuelven). Reglas en `ReglasRecepcion`, con pruebas unitarias en `ReglasRecepcionTest`. Requiere la API v5.1.22. | Dario Haziel Tambo Parra |
| v5.1.10 | 2026-11-29 | 5 | Acceso solo para el repartidor (permiso `entregas.repartir`, API v5.1.8) y sin campo de servidor: la dirección viene fija en el APK con `-PSGCP_API_URL`. Requiere la API v5.1.8 | Dario Haziel Tambo Parra |
| v5.2.1 | 2026-11-25 | 5 | Corrección (S-4): el acceso a la app se decide por el permiso `entregas.administrar` y no por el rol ADMINISTRACION, que ya no existe con los perfiles jerárquicos; el README indica cómo compilar el APK apuntando al servidor con `-PSGCP_API_URL` | Angel Sebastian Eguez Mur |
| v5.2.0 | 2026-11-23 | 5 | Interfaz con los colores y el logo de la web, ícono propio, indicador de señal, selector de fecha y hora, miniaturas de evidencia, llamar y ver en mapa, lista de capturas del teléfono, borrador que sobrevive a la cámara y «Atrás» que no cierra el formulario | Angel Sebastian Eguez Mur |
| v3.2.0 | 2026-11-14 | 3 | Captura de recepción sin conexión con Room, evidencia privada, cola Command, estados State y sincronización contra `recepciones/sincronizar` | Angel Sebastian Eguez Mur |
| v1.0.1 | 2026-11-07 | 1 | Corrección: el esquema de versiones aclara que MENOR es el número de parte y que la etiqueta de cierre del sprint es `vN.4.0` | Dario Haziel Tambo Parra |
| v1.0.0 | 2026-11-06 | 1 | Documentación: la aplicación no accede a la base de datos, de modo que el cambio de motor no la afecta | Dario Haziel Tambo Parra |
| v.0.1.0 | 2026-11-06 | 1 | Acceso con dirección de API configurable y base técnica del proyecto Android | Dario Haziel Tambo Parra |
