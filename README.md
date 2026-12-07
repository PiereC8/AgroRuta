# AgroRuta

Sistema web para negocios agrícolas que despachan su cosecha a distintos mercados. Permite registrar lotes, armar pedidos, despachar envíos con seguimiento en el mapa, calcular la ganancia real después de flete, merma y rechazo, y cobrar al comprador con comprobante electrónico.

Proyecto del curso Programación III (UPT).

## Qué hace

- Registro de lotes, compradores, destinos, transportistas y vehículos.
- Cotización de a qué destino conviene enviar cada lote (precio menos flete).
- Pedidos y envíos: despacho, salida en ruta y entrega con cantidad recibida, merma y rechazo.
- Liquidación automática de cada entrega (ingreso real, flete y ganancia real).
- Seguimiento en vivo: el conductor comparte su ubicación desde el celular y el comprador ve el mapa con un enlace.
- Cobro con Mercado Pago o, en modo de pruebas, con tarjeta, PayPal o código PagoEfectivo simulados; boleta o factura electrónica, y registro de la boleta emitida a mano en SUNAT.
- Panel de inicio con ganancia del mes, envíos en curso, merma y cobros pendientes.
- Código QR en los enlaces del conductor y del comprador, para abrirlos desde el celular sin escribir nada.
- Reportes del Dueño: ganancia, comparación con el período anterior (con el motivo del cambio), gráfico, rankings por destino, producto y comprador, filtros por período, producto y destino, y descarga en CSV o PDF.
- Equipo y avisos por correo: el Dueño pone el correo de cada persona y recibe avisos de pérdidas, merma alta, pagos, comprobantes con problemas, cobros vencidos y un resumen semanal; el Operador recibe las alertas de los envíos.
- Entrada con huella digital (Windows Hello o celular), registrada por el Dueño en Equipo.
- Un negocio por base de datos (multi-tenant) y dos roles: Dueño y Operador.

## Tecnologías

- Java 21 y Spring Boot 3.5
- MySQL 8 con Flyway para las migraciones
- Spring Security con JWT, WebSocket (STOMP) para el seguimiento
- HTML, CSS y JavaScript sin frameworks; mapas con Leaflet y OpenStreetMap
- Pruebas con JUnit 5, Mockito y ArchUnit
- OpenPDF para los reportes en PDF y Spring Mail para los avisos

## Estructura

El código sigue una arquitectura hexagonal:

```
src/main/java/pe/agroruta
├── domain          modelos y puertos (Java puro)
├── application     casos de uso
└── infrastructure  controladores web, base de datos, pasarela de pago, seguridad
```

Las pantallas están en `src/main/resources/static` y las migraciones en `src/main/resources/db/migration`.

## Cómo ejecutarlo

Necesitas Java 21 y una base de datos MySQL 8.

1. Copia `.env.example` a `.env` y completa los datos de la base de datos, el secreto del JWT y el usuario administrador de la plataforma.
2. Inicia la aplicación:

   ```
   ./mvnw spring-boot:run
   ```

3. Abre `http://localhost:8080/login.html`.

Si no configuras las llaves de Mercado Pago, el sistema usa un pago simulado, y los comprobantes también se simulan, así que se puede probar todo sin cuentas externas.

### Pago con código PagoEfectivo (simulado)

En el modo simulado, la página de pago del comprador ofrece «PagoEfectivo» además de tarjeta y PayPal. Al elegirlo, el sistema genera un código de pago (CIP) de 12 dígitos que vence a las 48 horas y el pago queda pendiente. Si el comprador vuelve a abrir la página, sigue viendo el código y su vencimiento. Mientras haya un código vigente no se puede generar otro.

Como no hay un agente ni un banco reales, la página tiene el botón «Simular pago en agente (solo demostración)» (`POST /api/publico/pago/simular-agente`). Ese botón aprueba el pago, deja el pedido pagado y emite el comprobante simulado. Es solo una simulación porque PagoEfectivo pide RUC para afiliarse; con las llaves de Mercado Pago configuradas, esta opción no aparece.

### Boleta emitida a mano en SUNAT

Si el negocio emite sus boletas por su cuenta en SUNAT (SOL), por ejemplo porque está en el Nuevo RUS y no tiene certificado digital, puede guardarlas en AgroRuta:

1. En **Pagos**, abre «Ver comprobante» en un pago aprobado.
2. En la parte «Boleta de SUNAT», escribe la serie (4 letras o números, por ejemplo `EB01`), el número y la fecha de emisión, y adjunta el PDF descargado de SUNAT (hasta 2 MB).
3. La columna «Boleta SUNAT» muestra el número; los pagos aprobados que aún no la tienen dicen «Falta».

El comprador ve el número en su página de pago y puede descargar el PDF. Cada pago tiene una sola boleta y no se puede repetir la misma serie y número. AgroRuta no se conecta con SUNAT para esto: no pide la clave SOL ni un certificado, solo guarda el PDF (tabla `boleta_sunat`). El comprobante simulado del sistema se mantiene igual.

### Comprobantes en el ambiente beta de SUNAT

Con `COMPROBANTES_PROVEEDOR=facturaciondirecta` en el `.env`, cada boleta o factura se envía al ambiente beta de SUNAT mediante la API de facturaciondirecta.com. La API arma el XML UBL 2.1, lo firma, lo envía y devuelve la constancia (CDR), el XML y un PDF. La beta no tiene validez tributaria y no pide RUC propio ni certificado digital; se puede usar el RUC de prueba `20000000001` (los datos del emisor van en las variables `EMISOR_*`). El producto se declara exonerado del IGV, porque se trata de productos agrícolas en estado natural.

El PDF del comprobante lo arma AgroRuta (botón «Descargar PDF» en Pagos y en la página de pago del comprador), con los mismos datos que se enviaron a SUNAT; no se usa el PDF del proveedor porque suma el IGV a la línea exonerada y lleva la marca de otra empresa. Solo se descarga si SUNAT aceptó el comprobante.

Limitaciones: el proveedor deja el XML en un enlace abierto, así que solo deben usarse datos de prueba. Para producción harían falta un RUC, un usuario SOL secundario, un certificado digital y un acuerdo con el proveedor.

### Datos escritos a mano

Varios datos se escriben a mano y podrían quedar repetidos escritos de otra forma. El sistema los guarda siempre igual:

- **Producto y chacra de origen**: si ya existe uno que solo cambia en mayúsculas, tildes o espacios («palta hass», «PALTA  Hass»), se usa el que ya estaba («Palta Hass»). Uno nuevo se guarda sin espacios de más y con la primera letra en mayúscula. Al registrar un lote, los campos Producto y Chacra sugieren los que ya existen (`GET /api/lotes/productos` y `GET /api/lotes/chacras`); el precio de un destino usa la misma lista de productos.
- **Placa**: en mayúsculas y con guion («abc123» y «ABC 123» se guardan «ABC-123»), así la placa única no deja registrar dos veces el mismo vehículo.
- **Destino**: un solo espacio entre palabras en el nombre y la ciudad («Mercado  Lima» es el mismo destino que «Mercado Lima»).
- **Código del negocio**: al entrar, recuperar la contraseña o entrar con huella se pasa a minúsculas («Chacra_Demo» entra a `chacra_demo`), porque la base de cada negocio se llama con ese código y en Linux MySQL distingue mayúsculas.

En Reportes, el ranking por comprador agrupa por comprador (no por nombre): dos compradores que se llaman igual salen por separado, con su número. Las migraciones `V30__unificar_productos.sql` y `V31__unificar_chacras_placas_y_destinos.sql` arreglaron lo que ya estaba guardado; si al arreglar una placa o un destino quedaba igual a otro, esa fila se dejó como estaba.

### Entrar con huella digital

Las personas del negocio pueden entrar con la huella de su laptop (Windows Hello) o de su celular, además de con su contraseña. Usa el estándar WebAuthn (passkeys): la huella nunca sale del equipo; el equipo firma un desafío y AgroRuta revisa la firma con la llave pública que guardó (tabla `credencial_huella`, biblioteca webauthn4j).

1. El Dueño abre **Equipo** en el equipo de la persona y pulsa «Agregar huella» en su fila; la persona pone su dedo. Si ese equipo no tiene Windows Hello activado, el botón explica cómo activarlo.
2. Al entrar, la persona escribe el negocio y su usuario y pulsa «Entrar con huella».

Entrar con huella respeta el bloqueo y la sesión única, y no pide el código por correo del Dueño (la huella ya es el segundo factor). Las huellas quedan ligadas al dominio de la página: `HUELLA_ORIGENES` (por defecto `URL_PUBLICA` o `http://localhost:8080`). Solo funciona con https o en localhost. Ojo: Windows Hello no distingue qué dedo es; cualquier huella dada de alta en esa cuenta de Windows puede entrar, por eso conviene registrar a cada persona en su propio equipo.

### Captcha «Desliza la pieza»

Para entrar con contraseña y para pedir el enlace de «¿Olvidaste tu contraseña?» hay que resolver un captcha propio, sin servicios de terceros: una vista aérea de parcelas con un hueco en forma de pieza de rompecabezas. La persona desliza la pieza con el control de abajo (mouse, dedo o flechas del teclado) hasta que encaje.

- `POST /api/auth/captcha` da un reto: el fondo y la pieza en PNG (dibujados en el servidor con Java2D: parcelas con surcos, camino y árboles al azar), la altura de la pieza y las medidas. La posición del hueco nunca sale del servidor como dato: solo está dibujada. Hay además un hueco falso, más tenue y a otra altura, para despistar a los programas.
- Al soltar la pieza, la página llama a `POST /api/auth/captcha/verificar` con `idReto` y `posicion` (píxeles desde la izquierda). Se aceptan 4 píxeles de error; al azar se acierta menos de 1 de cada 20. Si encaja, la página muestra «Verificación completada» y recibe un `pase`; si no, responde 400 y la página carga otro reto. Cada reto sirve para un solo intento y vence a los 3 minutos.
- El login y `/api/auth/recuperar` reciben el `pase`, que sirve una sola vez y vence a los 3 minutos (antes de eso la página prepara otro reto). Se revisa antes de la contraseña, así que un intento sin captcha no cuenta para el bloqueo de la cuenta. El administrador de la plataforma (sin negocio) no lo pide, y tampoco «Entrar con huella».
- Los retos y los pases van sellados con AES-256-GCM (clave derivada de `JWT_SECRETO`): el navegador no puede leerlos ni inventarlos, y siguen sirviendo aunque el servidor se reinicie (Render lo duerme tras 15 minutos sin uso). En memoria solo se recuerdan los ya usados, para que no se repitan.

Por esto `despliegue/cargar_demo.py` ya no puede entrar como Dueño u Operador por la API (no resuelve el captcha); los datos de demostración que ya están cargados no cambian.

### Correo de los avisos

Los avisos salen por SMTP. Con Gmail hace falta una contraseña de aplicación (Cuenta de Google, Seguridad, Verificación en dos pasos, Contraseñas de aplicaciones). En el `.env`:

```
CORREO_USUARIO=tu-cuenta@gmail.com
CORREO_CLAVE_APLICACION=la-contraseña-de-aplicación
```

Si se dejan vacíos, los correos se simulan: no salen, pero quedan en el historial de la pantalla Equipo. Desde esa pantalla también se puede enviar un correo de prueba.

### Con Docker

No hace falta instalar Java ni MySQL, solo Docker:

```
docker compose up --build
```

Levanta MySQL y AgroRuta en `http://localhost:8080` (usuario administrador `admin`, clave `admin-local-123`), con pagos, comprobantes y DNI/RUC simulados. Con `docker compose --profile completo up --build` también se levantan integraciones (8081) y consultas (8082), que se construyen desde `../codigo/agroruta-integraciones` y `../codigo/agroruta-consultas` (se pueden cambiar con `INTEGRACIONES_DIR` y `CONSULTAS_DIR`). Es solo para desarrollo y demostración: las claves son de ejemplo.

## Pruebas

```
./mvnw verify
```

GitHub Actions corre las pruebas en cada push y además levanta MySQL y AgroRuta con Docker para comprobar que el contenedor arranca. La cobertura se mide con JaCoCo (`./mvnw -Pcobertura verify`, informe en `target/site/jacoco/index.html`) y la analiza SonarQube Cloud cuando el repositorio tiene el secreto `SONAR_TOKEN` y las variables `SONAR_ORGANIZATION` y `SONAR_PROJECT_KEY`.

## Despliegue en el VPS

La carpeta `despliegue/` tiene lo necesario para un VPS Ubuntu, sin contenedores: el servicio systemd (reinicia la aplicación si se cae), la configuración de Nginx (proxy, WebSocket y página de mantenimiento) y dos scripts.

1. En el VPS, como root, una sola vez: `bash instalar.sh tu-dominio`. Instala Java 21, MySQL 8 y Nginx, crea la base y su usuario (bases con sufijo `_prod`), genera las claves en `/opt/agroruta/.env` y activa el firewall. La clave del administrador queda en `/root/agroruta-admin.txt`.
2. Desde la PC, para cada versión nueva: `bash despliegue/desplegar.sh root@IP`. Compila, sube el `.jar` y reinicia el servicio.
3. HTTPS: `certbot --nginx -d tu-dominio --redirect` (el certificado se renueva solo).

### Mantener despierta la aplicación en Render

El plan gratuito de Render duerme la aplicación tras 15 minutos sin uso y la primera visita espera hasta dos minutos. Para evitarlo, el VPS la llama cada 10 minutos con un temporizador de systemd (`despliegue/agroruta-despierto.service` y `.timer`, copiados a `/etc/systemd/system/` y activados con `systemctl enable --now agroruta-despierto.timer`). Una aplicación encendida todo el mes usa unas 744 de las 750 horas gratuitas de Render. Si aun así tarda, el login muestra «Estableciendo una conexión segura con el sistema» y entra solo cuando responde.

