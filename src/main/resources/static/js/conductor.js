'use strict';

(function () {
    const INTERVALO_MS = 15000;
    const TIEMPO_ACUSE_MS = 10000;
    const ESPERA_MAXIMA_RECONEXION_MS = 10000;
    const REFRESCO_CLIMA_MS = 15 * 60 * 1000;

    const $ = (id) => document.getElementById(id);
    const token = new URLSearchParams(location.hash.slice(1)).get('t');
    // Marca para separar la cola por enlace: los últimos caracteres del token bastan y no lo guardan entero.
    const huellaEnlace = token ? token.slice(-16) : '';
    // RF-21 / RFF-10 (retoma solo): si el conductor ya aceptó con este enlace y cierra o recarga la página, al volver retoma solo.
    // Cómo: se guarda en localStorage una marca con la huella del enlace (no el token entero).
    const CLAVE_ACEPTADO = 'agroruta-conductor-aceptado:' + huellaEnlace;

    function recordarAceptado(si) {
        try {
            if (si) {
                localStorage.setItem(CLAVE_ACEPTADO, String(Date.now()));
            } else {
                localStorage.removeItem(CLAVE_ACEPTADO);
            }
        } catch (e) {
            // Sin almacenamiento (modo privado): tendrá que pulsar el botón otra vez.
        }
    }

    function yaAcepto() {
        try {
            return localStorage.getItem(CLAVE_ACEPTADO) !== null;
        } catch (e) {
            return false;
        }
    }

    const estado = {
        compartiendo: false,
        gpsActivo: true,
        gpsAvisado: true,
        enviando: false,
        cliente: null,
        temporizador: null,
        reconexion: null,
        intentos: 0,
        acuses: new Map(),
        bloqueoPantalla: null,
        ultimaEnviada: null
    };

    const cola = (function () {
        const memoria = new Map();
        let base = null;

        function abrir() {
            return new Promise((ok, mal) => {
                const peticion = indexedDB.open('agroruta-conductor', 1);
                peticion.onupgradeneeded = () => peticion.result.createObjectStore('cola', {keyPath: 'idLocal'});
                peticion.onsuccess = () => ok(peticion.result);
                peticion.onerror = () => mal(peticion.error);
            });
        }

        async function obtenerBase() {
            if (base === null) {
                try {
                    base = await abrir();
                } catch (e) {
                    base = false; // Sin IndexedDB (modo privado): se guarda solo en memoria.
                }
            }
            return base;
        }

        function transaccion(bd, modo, accion) {
            return new Promise((ok, mal) => {
                const t = bd.transaction('cola', modo);
                const peticion = accion(t.objectStore('cola'));
                t.oncomplete = () => ok(peticion.result);
                t.onerror = () => mal(t.error);
                t.onabort = () => mal(t.error);
            });
        }

        return {
            async agregar(posicion) {
                const bd = await obtenerBase();
                if (!bd) {
                    memoria.set(posicion.idLocal, posicion);
                    return;
                }
                await transaccion(bd, 'readwrite', (s) => s.put(posicion));
            },
            // Solo las posiciones de este enlace. Las que quedaron de otro envío en este celular se descartan: no
            // deben mandarse al envío actual (el servidor las rechazaría y detendría al conductor).
            async todas() {
                const bd = await obtenerBase();
                const lista = bd ? await transaccion(bd, 'readonly', (s) => s.getAll()) : [...memoria.values()];
                const ajenas = lista.filter((p) => p.enlace !== huellaEnlace);
                for (const p of ajenas) {
                    await this.borrar(p.idLocal);
                }
                return lista.filter((p) => p.enlace === huellaEnlace).sort((a, b) => a.fechaMs - b.fechaMs);
            },
            async borrar(idLocal) {
                const bd = await obtenerBase();
                if (!bd) {
                    memoria.delete(idLocal);
                    return;
                }
                await transaccion(bd, 'readwrite', (s) => s.delete(idLocal));
            }
        };
    })();

    function mostrar(idSeccion, visible) {
        $(idSeccion).classList.toggle('oculto', !visible);
    }

    function aviso(texto, clase) {
        const p = document.createElement('p');
        p.className = 'mensaje ' + (clase || 'aviso');
        p.textContent = texto;
        $('mensajes').replaceChildren(p);
    }

    function limpiarAviso() {
        $('mensajes').replaceChildren();
    }

    function estadoPrincipal(texto, clase) {
        const caja = $('estado-principal');
        caja.textContent = texto;
        caja.className = 'mensaje ' + clase;
    }

    async function actualizarPendientes() {
        $('dato-pendientes').textContent = String((await cola.todas()).length);
    }

    function actualizarConexion(conectado) {
        $('dato-conexion').textContent = conectado ? 'Conectado' : 'Sin señal (guardando posiciones)';
        if (estado.compartiendo) {
            if (conectado && estado.gpsActivo) {
                estadoPrincipal('Compartiendo tu ubicación.', 'ok');
            } else if (!estado.gpsActivo) {
                estadoPrincipal('GPS desactivado: actívalo para seguir compartiendo.', 'error');
            } else {
                estadoPrincipal('Sin señal. Guardando tus posiciones para enviarlas luego.', 'aviso');
            }
        }
    }

    function esperarAcuse(clave) {
        return new Promise((ok, mal) => {
            const reloj = setTimeout(() => {
                estado.acuses.delete(clave);
                mal(new Error('Sin respuesta del servidor'));
            }, TIEMPO_ACUSE_MS);
            estado.acuses.set(clave, (acuse) => {
                clearTimeout(reloj);
                estado.acuses.delete(clave);
                ok(acuse);
            });
        });
    }

    function alMensaje(destino, cuerpo) {
        if (destino === '/user/queue/acuses') {
            const clave = cuerpo.tipo === 'POSICION' ? cuerpo.idLocal : cuerpo.tipo;
            const resolver = estado.acuses.get(clave);
            if (resolver) {
                resolver(cuerpo);
            }
        } else if (destino === '/user/queue/errores') {
            aviso(cuerpo.detalle, 'aviso');
        }
    }

    async function conectar() {
        const cliente = new ClienteStomp(window.AgroRutaConfig.urlWebSocket, {token}, {
            alMensaje,
            alError: () => {
            },
            alCerrar: (estabaConectado) => {
                if (estado.cliente === cliente) {
                    estado.cliente = null;
                    actualizarConexion(false);
                    if (estado.compartiendo) {
                        programarReconexion();
                    }
                }
            }
        });
        await cliente.conectar();
        cliente.suscribir('/user/queue/acuses');
        cliente.suscribir('/user/queue/errores');
        estado.cliente = cliente;
        estado.intentos = 0;
        actualizarConexion(true);
        return cliente;
    }

    function programarReconexion(esperaForzadaMs) {
        if (estado.reconexion !== null || !estado.compartiendo) {
            return;
        }
        const espera = esperaForzadaMs !== undefined ? esperaForzadaMs
            : Math.min(2000 * Math.pow(2, estado.intentos), ESPERA_MAXIMA_RECONEXION_MS);
        estado.intentos += 1;
        estado.reconexion = setTimeout(async () => {
            estado.reconexion = null;
            try {
                await conectar();
                await avisarEstadoGpsPendiente();
                await vaciarCola();
            } catch (e) {
                if (e && /autorizado|inválido/i.test(e.message)) {
                    detener('El enlace ya no es válido. Pide uno nuevo al operador.');
                    return;
                }
                programarReconexion();
            }
        }, espera);
    }

    function obtenerUbicacion() {
        return new Promise((ok, mal) => {
            navigator.geolocation.getCurrentPosition(ok, mal,
                {enableHighAccuracy: true, timeout: 10000, maximumAge: 5000});
        });
    }

    async function vaciarCola() {
        if (estado.enviando || !estado.cliente) {
            return;
        }
        estado.enviando = true;
        try {
            for (const posicion of await cola.todas()) {
                if (!estado.cliente) {
                    break;
                }
                const espera = esperarAcuse(posicion.idLocal);
                const {enlace, ...datos} = posicion; // la marca del enlace no viaja al servidor
                estado.cliente.enviar('/app/posicion', datos);
                let acuse;
                try {
                    acuse = await espera;
                } catch (e) {
                    // Sin respuesta: la conexión no sirve. Se cierra y se reintenta; la cola sigue intacta.
                    if (estado.cliente) {
                        estado.cliente.cerrar();
                    }
                    break;
                }
                await cola.borrar(posicion.idLocal);
                if (acuse.estado === 'RECHAZADA') {
                    aviso('Una posición fue rechazada: ' + acuse.detalle, 'aviso');
                    if (/no corresponde al tiempo|no está en ruta/i.test(acuse.detalle || '')) {
                        detener('El envío ya terminó. Gracias.');
                        return;
                    }
                } else {
                    estado.ultimaEnviada = posicion;
                    $('dato-ultima').textContent = new Date(posicion.fechaMs).toLocaleTimeString();
                    $('dato-precision').textContent = posicion.precisionMetros
                        ? Math.round(posicion.precisionMetros) + ' m' : '-';
                }
            }
        } finally {
            estado.enviando = false;
            await actualizarPendientes();
        }
    }

    async function avisarEstadoGpsPendiente() {
        if (estado.cliente && !estado.gpsAvisado) {
            estado.cliente.enviar('/app/estado-gps', {gpsActivo: estado.gpsActivo});
            estado.gpsAvisado = true;
        }
    }

    function marcarGps(activo) {
        if (estado.gpsActivo === activo) {
            return;
        }
        estado.gpsActivo = activo;
        estado.gpsAvisado = false;
        actualizarConexion(!!estado.cliente);
        avisarEstadoGpsPendiente().catch(() => {
        });
    }

    async function tomarPosicion() {
        if (!estado.compartiendo) {
            return;
        }
        try {
            const lectura = await obtenerUbicacion();
            if (!estado.gpsActivo) {
                limpiarAviso();
            }
            marcarGps(true);
            estado.ultimaLectura = {latitud: lectura.coords.latitude, longitud: lectura.coords.longitude};
            await cola.agregar({
                idLocal: crypto.randomUUID(),
                enlace: huellaEnlace,
                latitud: lectura.coords.latitude,
                longitud: lectura.coords.longitude,
                precisionMetros: lectura.coords.accuracy,
                fechaMs: lectura.timestamp
            });
            await actualizarPendientes();
            await vaciarCola();
        } catch (e) {
            if (e && (e.code === 1 || e.code === 2)) {
                marcarGps(false);
                aviso(e.code === 1
                    ? 'Se bloqueó el permiso de ubicación. Actívalo en los ajustes del navegador.'
                    : 'No se encuentra la ubicación. Activa el GPS del celular.', 'error');
            } else if (!e || e.code !== 3) {
                aviso('No se pudo guardar o enviar la posición. Se reintentará.', 'aviso');
            }
        }
    }

    async function mantenerPantallaEncendida() {
        try {
            if ('wakeLock' in navigator) {
                estado.bloqueoPantalla = await navigator.wakeLock.request('screen');
            }
        } catch (e) {
            // Si no se puede, el conductor debe dejar la pantalla encendida a mano.
        }
    }

    async function comenzar(automatico) {
        limpiarAviso();
        if (automatico) {
            aviso('Retomando el envío de tu ubicación…', 'aviso');
        }
        $('comenzar').disabled = true;
        if (!('geolocation' in navigator)) {
            aviso('Este navegador no permite obtener la ubicación. Usa Chrome o Safari actualizados.', 'error');
            $('comenzar').disabled = false;
            return;
        }
        try {
            await obtenerUbicacion();
        } catch (e) {
            aviso(e.code === 1
                ? 'Permiso de ubicación denegado. Actívalo en los ajustes del navegador y vuelve a intentar.'
                : 'No se pudo obtener tu ubicación. Activa el GPS del celular y vuelve a intentar.', 'error');
            $('comenzar').disabled = false;
            return;
        }
        try {
            const cliente = await conectar();
            const espera = esperarAcuse('INICIO');
            cliente.enviar('/app/iniciar', {gpsActivo: true, permisoUbicacion: true, consentimiento: true});
            const acuse = await espera;
            if (acuse.estado !== 'ACEPTADA') {
                recordarAceptado(false);
                cliente.cerrar();
                aviso(acuse.detalle || 'No se pudo iniciar.', 'error');
                $('comenzar').disabled = false;
                return;
            }
        } catch (e) {
            const invalido = /autorizado|inválido/i.test(e.message);
            if (invalido) {
                recordarAceptado(false);
            }
            aviso(invalido
                ? 'El enlace ya no es válido. Pide uno nuevo al operador.'
                : 'No se pudo conectar. Revisa tu señal e intenta de nuevo.', 'error');
            $('comenzar').disabled = false;
            return;
        }
        estado.compartiendo = true;
        recordarAceptado(true);
        limpiarAviso();
        mostrar('consentimiento', false);
        mostrar('compartiendo', true);
        mostrar('vias', true);
        await mantenerPantallaEncendida();
        await actualizarPendientes();
        await tomarPosicion();
        estado.temporizador = setInterval(tomarPosicion, INTERVALO_MS);
        // Con la primera posición el servidor ya tiene la ruta completa.
        actualizarClima();
        actualizarVias();
    }

    // Avisos de SENAMHI del camino. Si no hay señal o falla, se deja lo último que se mostró.
    async function actualizarClima() {
        try {
            const respuesta = await fetch('/api/publico/clima',
                {headers: {'X-Token-Seguimiento': token}, cache: 'no-store'});
            if (respuesta.ok) {
                window.Clima.pintar($('clima'), await respuesta.json());
            }
        } catch (e) {
            // Sin señal: se reintenta en la próxima vuelta.
        }
    }

    // VÍAS BLOQUEADAS: el conductor reporta con un toque donde está; y ve las que otros reportaron cerca.
    const TIPOS_VIA = {BLOQUEO: 'Vía bloqueada', HUAICO: 'Huaico o derrumbe', ACCIDENTE: 'Accidente',
        OTRO: 'Otro problema'};
    const RADIO_VIAS_KM = 30;

    function kmEntre(a, b) {
        const rad = Math.PI / 180;
        const dLat = (b.latitud - a.latitud) * rad;
        const dLon = (b.longitud - a.longitud) * rad;
        const h = Math.sin(dLat / 2) ** 2
            + Math.cos(a.latitud * rad) * Math.cos(b.latitud * rad) * Math.sin(dLon / 2) ** 2;
        return 2 * 6371 * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    async function reportarVia(tipo, boton) {
        boton.disabled = true;
        try {
            const lectura = await obtenerUbicacion();
            const respuesta = await fetch('/api/publico/vias', {method: 'POST', cache: 'no-store',
                headers: {'X-Token-Seguimiento': token, 'Content-Type': 'application/json'},
                body: JSON.stringify({latitud: lectura.coords.latitude, longitud: lectura.coords.longitude, tipo})});
            const datos = await respuesta.json().catch(() => null);
            if (!respuesta.ok) {
                throw new Error(datos && typeof datos.error === 'string' ? datos.error : 'No se pudo reportar.');
            }
            aviso('Gracias. Reportaste «' + TIPOS_VIA[tipo] + '» aquí. Vence sola en 24 horas.', 'ok');
            actualizarVias();
        } catch (e) {
            aviso(e && e.code ? 'No se encuentra tu ubicación. Activa el GPS para reportar.'
                : (e.message || 'No se pudo reportar. Revisa tu señal.'), 'error');
        } finally {
            boton.disabled = false;
        }
    }

    async function actualizarVias() {
        const caja = $('vias-cerca');
        try {
            const respuesta = await fetch('/api/publico/vias', {headers: {'X-Token-Seguimiento': token},
                cache: 'no-store'});
            if (!respuesta.ok) {
                return;
            }
            const vias = await respuesta.json();
            const aqui = estado.ultimaLectura;
            const cerca = aqui ? vias.map((v) => Object.assign({km: kmEntre(aqui, v)}, v))
                .filter((v) => v.km <= RADIO_VIAS_KM).sort((a, b) => a.km - b.km) : [];
            caja.replaceChildren();
            if (cerca.length) {
                const p = document.createElement('p');
                p.className = 'mensaje aviso';
                p.textContent = 'Cerca de ti: ' + cerca.slice(0, 3).map((v) => v.tipoTexto + ' a '
                    + (v.km < 1 ? 'menos de 1 km' : Math.round(v.km) + ' km')
                    + (v.descripcion ? ' (' + v.descripcion + ')' : '')).join('; ') + '.';
                caja.append(p);
            }
        } catch (e) {
            // Sin señal: se reintenta en la próxima vuelta.
        }
    }

    function detener(motivo) {
        estado.compartiendo = false;
        recordarAceptado(false);
        clearInterval(estado.temporizador);
        clearTimeout(estado.reconexion);
        estado.reconexion = null;
        if (estado.cliente) {
            estado.cliente.cerrar();
            estado.cliente = null;
        }
        if (estado.bloqueoPantalla) {
            estado.bloqueoPantalla.release().catch(() => {
            });
        }
        mostrar('compartiendo', false);
        mostrar('vias', false);
        mostrar('consentimiento', false);
        aviso(motivo || 'Dejaste de compartir tu ubicación.', 'ok');
    }

    function vigilarPermiso() {
        if (!navigator.permissions || !navigator.permissions.query) {
            return;
        }
        navigator.permissions.query({name: 'geolocation'}).then((permiso) => {
            permiso.onchange = () => {
                if (estado.compartiendo) {
                    marcarGps(permiso.state !== 'denied');
                }
            };
        }).catch(() => {
        });
    }

    // RF-21 / RFF-10: al abrir la página, si ya había aceptado, vuelve a compartir sin pulsar el botón.
    // Solo si el permiso de ubicación sigue concedido: así no aparece ninguna ventana del navegador sin que la pida.
    function retomarSiYaAcepto() {
        if (!yaAcepto() || !navigator.permissions || !navigator.permissions.query) {
            return;
        }
        navigator.permissions.query({name: 'geolocation'}).then((permiso) => {
            if (permiso.state === 'granted' && !estado.compartiendo) {
                comenzar(true);
            }
        }).catch(() => {
        });
    }

    function reconectarYa() {
        if (!estado.compartiendo || estado.cliente) {
            return;
        }
        clearTimeout(estado.reconexion);
        estado.reconexion = null;
        estado.intentos = 0;
        programarReconexion(0);
    }

    document.addEventListener('visibilitychange', () => {
        if (document.visibilityState === 'visible' && estado.compartiendo) {
            mantenerPantallaEncendida();
            reconectarYa();
            // No esperar al siguiente turno de 15 s: el mapa se pone al día apenas vuelve.
            tomarPosicion();
        }
    });
    window.addEventListener('online', reconectarYa);

    if (!token) {
        mostrar('sin-enlace', true);
    } else {
        mostrar('consentimiento', true);
        actualizarClima();
        setInterval(actualizarClima, REFRESCO_CLIMA_MS);
        setInterval(actualizarVias, REFRESCO_CLIMA_MS);
        document.querySelectorAll('#vias [data-tipo]').forEach((b) =>
            b.addEventListener('click', () => reportarVia(b.dataset.tipo, b)));
        $('comenzar').addEventListener('click', () => comenzar(false));
        $('detener').addEventListener('click', () => detener());
        vigilarPermiso();
        retomarSiYaAcepto();
    }
})();
