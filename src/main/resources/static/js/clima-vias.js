// CLIMA Y VÍAS: mapa con los avisos de SENAMHI (zonas por nivel), los envíos activos del negocio y las vías
// con problema que reportan conductores y negocios. Desde aquí el Dueño u Operador también reporta una vía.
// El nivel de cada aviso se lee por su símbolo y su nombre, no solo por el color.
'use strict';

(function () {
    if (!window.Estructura.montar({activo: 'clima', titulo: () => 'Clima y vías'})) {
        return;
    }

    const $ = (id) => document.getElementById(id);
    const el = window.Ui.el;
    const SIMBOLOS = {2: '▲', 3: '▲▲', 4: '▲▲▲'};
    const NOMBRES = {2: 'amarillo', 3: 'naranja', 4: 'rojo'};
    const ESTADOS = {PROGRAMADO: 'Programado', EN_RUTA: 'En ruta'};
    const TIPOS = [['BLOQUEO', 'Vía bloqueada'], ['HUAICO', 'Huaico o derrumbe'], ['ACCIDENTE', 'Accidente'],
        ['OBRAS', 'Obras en la vía'], ['OTRO', 'Otro problema']];
    // A cuántos metros de un camino o destino una vía con problema cuenta como «en tu ruta».
    const CERCA_METROS = 3000;
    const REFRESCO_MS = 60000;

    const vista = L.map('mapa', {zoomControl: true});
    window.MapaPeru.capaBase(vista, {maxZoom: 18, attribution: '&copy; OpenStreetMap · Avisos: SENAMHI'});
    window.MapaPeru.limitar(vista);
    vista.fitBounds([[-18.4, -81.4], [0.05, -68.6]]);
    const capaZonas = L.layerGroup().addTo(vista);
    const capaEnvios = L.layerGroup().addTo(vista);
    const capaVias = L.layerGroup().addTo(vista);

    let datos = {clima: {estado: 'SIN_DATOS', zonas: []}, envios: []};
    let vias = [];
    let reportando = false;

    function icono(html, clase, tamano) {
        return L.divIcon({className: '', html: '<div class="' + clase + '">' + html + '</div>',
            iconSize: [tamano, tamano], iconAnchor: [tamano / 2, tamano / 2]});
    }

    function distancia(a, b) {
        return L.latLng(a.latitud, a.longitud).distanceTo(L.latLng(b.latitud, b.longitud));
    }

    /** Vías con problema a menos de 3 km del camino que falta o del destino de un envío. */
    function viasCercaDe(envio) {
        const puntos = envio.camino.slice();
        if (envio.destino) {
            puntos.push(envio.destino);
        }
        if (envio.posicion) {
            puntos.push(envio.posicion);
        }
        return vias.filter((v) => puntos.some((p) => distancia(p, v) <= CERCA_METROS));
    }

    function textoNivel(nivel) {
        return SIMBOLOS[nivel] + ' Aviso ' + NOMBRES[nivel];
    }

    function pintarZonas() {
        capaZonas.clearLayers();
        // Primero las leves, para que las graves queden encima.
        const zonas = datos.clima.zonas.slice().sort((a, b) => a.nivel - b.nivel);
        for (const z of zonas) {
            for (const anillo of z.anillos) {
                L.polygon(anillo.map((p) => [p.latitud, p.longitud]), {className: 'clima-zona clima-zona--' + z.nivel,
                    weight: 1.5, fillOpacity: 0.25})
                    .bindPopup(() => {
                        const caja = el('div');
                        caja.append(el('strong', null, textoNivel(z.nivel)), el('p', null, z.titulo));
                        if (z.recomendacion) {
                            caja.append(el('p', 'suave', z.recomendacion));
                        }
                        return caja;
                    })
                    .addTo(capaZonas);
            }
        }
    }

    function pintarEnvios() {
        capaEnvios.clearLayers();
        for (const e of datos.envios) {
            if (e.camino.length > 1) {
                L.polyline(e.camino.map((p) => [p.latitud, p.longitud]), {className: 'ruta-envio', weight: 4})
                    .addTo(capaEnvios);
            }
            const punto = e.posicion || e.destino;
            if (punto) {
                L.marker([punto.latitud, punto.longitud], {icon: icono(String(e.idEnvio), 'marcador-envio', 28),
                    title: 'Envío ' + e.idEnvio, keyboard: true})
                    .bindPopup('Envío ' + e.idEnvio + ' · ' + ESTADOS[e.estadoEnvio] + ' a ' + e.nombreDestino)
                    .addTo(capaEnvios);
            }
        }
    }

    function pintarVias() {
        capaVias.clearLayers();
        for (const v of vias) {
            L.marker([v.latitud, v.longitud], {icon: icono('!', 'marcador-via', 26), title: v.tipoTexto,
                keyboard: true})
                .bindPopup(() => {
                    const caja = el('div');
                    caja.append(el('strong', null, v.tipoTexto),
                        el('p', 'suave', (v.origen === 'CONDUCTOR' ? 'Reportado por un conductor' : 'Reportado por un '
                            + 'negocio') + ' · ' + window.Ui.fecha(v.fechaReporte)));
                    if (v.descripcion) {
                        caja.append(el('p', null, v.descripcion));
                    }
                    return caja;
                })
                .addTo(capaVias);
        }
    }

    function pintarListaEnvios() {
        const caja = $('lista-envios');
        caja.replaceChildren();
        if (!datos.envios.length) {
            caja.append(el('p', 'suave', 'No tienes envíos programados ni en ruta.'));
            return;
        }
        const lista = el('ul', 'lista-mapa');
        for (const e of datos.envios) {
            const item = el('li');
            const boton = el('button', 'lista-mapa__boton');
            boton.type = 'button';
            boton.append(el('strong', null, 'Envío ' + e.idEnvio), el('span', 'suave', ' · ' + ESTADOS[e.estadoEnvio]
                + ' a ' + e.nombreDestino));
            const notas = el('span', 'lista-mapa__notas');
            if (e.nivelClima >= 2) {
                notas.append(window.Ui.etiqueta(textoNivel(e.nivelClima), e.nivelClima >= 3 ? 'error' : 'espera'));
            }
            const cerca = viasCercaDe(e);
            if (cerca.length) {
                notas.append(window.Ui.etiqueta(cerca.length === 1 ? '1 vía con problema cerca'
                    : cerca.length + ' vías con problema cerca', 'error'));
            }
            if (!e.destino) {
                notas.append(el('span', 'suave', 'El destino no tiene ubicación en el mapa.'));
            }
            boton.append(notas);
            boton.addEventListener('click', () => {
                const puntos = e.camino.map((p) => [p.latitud, p.longitud]);
                [e.posicion, e.destino].filter(Boolean).forEach((p) => puntos.push([p.latitud, p.longitud]));
                if (puntos.length) {
                    vista.fitBounds(L.latLngBounds(puntos).pad(0.3), {maxZoom: 12});
                }
            });
            item.append(boton);
            lista.append(item);
        }
        caja.append(lista);
    }

    function pintarListaVias() {
        const caja = $('lista-vias');
        caja.replaceChildren();
        if (!vias.length) {
            caja.append(el('p', 'suave', 'Nadie reportó problemas en las vías en las últimas 24 horas.'));
            return;
        }
        const lista = el('ul', 'lista-mapa');
        for (const v of vias) {
            const item = el('li', 'lista-mapa__fila');
            const ir = el('button', 'lista-mapa__boton');
            ir.type = 'button';
            ir.append(el('strong', null, v.tipoTexto), el('span', 'suave', ' · ' + window.Ui.fecha(v.fechaReporte)
                + (v.propia ? ' · tu reporte' : '')));
            if (v.descripcion) {
                ir.append(el('span', 'lista-mapa__notas', v.descripcion));
            }
            ir.addEventListener('click', () => vista.setView([v.latitud, v.longitud], 12));
            item.append(ir);
            if (v.propia) {
                item.append(window.Ui.boton('Ya pasó', 'boton-secundario', () => retirar(v)));
            }
            lista.append(item);
        }
        caja.append(lista);
    }

    function pintarListaAvisos() {
        const caja = $('lista-avisos');
        caja.replaceChildren();
        const c = datos.clima;
        const estado = $('estado-clima');
        estado.textContent = c.estado === 'DESACTIVADO' ? 'El servicio de clima no está conectado.'
            : c.estado === 'SIN_DATOS' ? 'Ahora no hay datos de SENAMHI: no se puede asegurar que no haya avisos.'
                : c.datosCompletos ? '' : 'Falta información de alguna fuente de SENAMHI: puede haber más avisos.';
        if (c.estado === 'SIN_AVISOS') {
            caja.append(el('p', 'suave', 'No hay avisos vigentes de SENAMHI.'));
            return;
        }
        if (!c.zonas.length) {
            caja.append(el('p', 'suave', estado.textContent));
            return;
        }
        for (const z of c.zonas.slice().sort((a, b) => b.nivel - a.nivel)) {
            const item = el('div', 'clima-aviso clima-aviso--' + z.nivel);
            item.append(el('p', 'clima-aviso__nivel', textoNivel(z.nivel)), el('strong', null, z.titulo));
            if (z.recomendacion) {
                item.append(el('p', 'suave', z.recomendacion));
            }
            item.append(el('p', 'suave', 'Emitido ' + (z.emitido ? window.Ui.dia(z.emitido) : '—')
                + (z.desactualizado ? ' · puede estar desactualizado' : '') + ' · ' + (z.fuente || 'SENAMHI')));
            const ver = window.Ui.boton('Ver en el mapa', 'boton-secundario', () => {
                const puntos = z.anillos.flat().map((p) => [p.latitud, p.longitud]);
                if (puntos.length) {
                    vista.fitBounds(L.latLngBounds(puntos), {maxZoom: 10});
                }
            });
            item.append(ver);
            caja.append(item);
        }
    }

    function pintarTodo() {
        pintarZonas();
        pintarEnvios();
        pintarVias();
        pintarListaEnvios();
        pintarListaVias();
        pintarListaAvisos();
    }

    async function cargar() {
        window.Ui.errorDePagina('');
        try {
            [datos, vias] = await Promise.all([window.Api.pedir('/api/envios/mapa-clima'),
                window.Api.pedir('/api/vias')]);
            pintarTodo();
        } catch (error) {
            window.Ui.errorDePagina(error.message);
        }
    }

    // ---- Reportar una vía: se activa el modo, se toca el mapa y se completa qué pasa ----

    function modoReporte(activo) {
        reportando = activo;
        $('modo-reporte').classList.toggle('oculto', !activo);
        $('mapa').classList.toggle('mapa--eligiendo', activo);
        if (activo) {
            $('modo-reporte').focus();
        }
    }

    vista.on('click', async (evento) => {
        if (!reportando) {
            return;
        }
        modoReporte(false);
        const punto = evento.latlng;
        const temporal = L.marker(punto, {icon: icono('!', 'marcador-via marcador-via--nuevo', 26)}).addTo(vista);
        const creada = await window.Ui.panel({
            titulo: 'Reportar vía con problema',
            texto: 'Lo verán todos los negocios de AgroRuta (sin saber quién lo reportó). Vence solo en 24 horas.',
            textoEnviar: 'Reportar',
            campos: [
                {id: 'tipo', etiqueta: '¿Qué pasa?', tipo: 'select', requerido: true,
                    opciones: TIPOS.map(([valor, texto]) => ({valor, texto}))},
                {id: 'descripcion', etiqueta: 'Detalle', tipo: 'texto',
                    marcador: 'Ej.: paro en el km 120, pasan solo autos'}
            ],
            enviar: (v) => window.Api.pedir('/api/vias', {metodo: 'POST', cuerpo: {latitud: punto.lat,
                longitud: punto.lng, tipo: v.tipo, descripcion: v.descripcion}})
        });
        temporal.remove();
        if (creada) {
            window.Ui.aviso('Vía reportada');
            cargar();
        }
    });

    async function retirar(v) {
        const acepto = await window.Ui.confirmar({
            titulo: 'Quitar el reporte',
            texto: '¿La vía ya está libre? El reporte se quitará del mapa para todos.',
            textoAceptar: 'Sí, ya pasó',
            enviar: async () => {
                await window.Api.pedir('/api/vias/' + v.idVia, {metodo: 'DELETE'});
                return true;
            }
        });
        if (acepto) {
            window.Ui.aviso('Reporte quitado');
            cargar();
        }
    }

    $('accion-principal').addEventListener('click', () => modoReporte(!reportando));
    $('cancelar-reporte').addEventListener('click', () => modoReporte(false));
    document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape' && reportando) {
            modoReporte(false);
        }
    });
    window.Ui.alReintentar(cargar);
    cargar();
    // Las posiciones y los reportes cambian: se refresca cada minuto mientras la pestaña está a la vista.
    setInterval(() => {
        if (!document.hidden && !reportando && !document.querySelector('.panel')) {
            cargar();
        }
    }, REFRESCO_MS);
})();
