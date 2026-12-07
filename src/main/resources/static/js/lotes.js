// RFF-05 y RFF-06: pantalla Lotes (registrar, ver historial y cotizar dónde vender).
'use strict';

(function () {
    if (!window.Estructura.montar({activo: 'lotes', titulo: () => 'Lotes'})) {
        return;
    }

    const $ = (id) => document.getElementById(id);
    const el = window.Ui.el;
    const ESTADOS = {
        REGISTRADO: ['Disponible', ''], RESERVADO: ['Reservado', 'espera'], DESPACHADO: ['En camino', 'espera'],
        ENTREGADO: ['Entregado, con saldo', ''], LIQUIDADO: ['Liquidado', 'neutro']
    };
    const EVENTOS = {CANCELACION: 'Cancelación', CORRECCION: 'Entrega corregida', REGISTRO: 'Registrado', RESERVA: 'Reservado por un pedido', DESPACHO: 'Despachado',
        ENTREGA: 'Entregado', LIQUIDACION: 'Liquidado'};
    const MOTIVOS = {SIN_PRECIO: 'falta el precio por kilo', SIN_TARIFA: 'falta el flete'};

    function hoy() {
        return new Date().toLocaleDateString('en-CA');
    }

    // RFF-05: formulario para registrar un lote.
    // Con «borrador» (lo que se entendió al dictar o escribir), el formulario llega ya lleno para revisarlo.
    async function registrar(borrador) {
        const b = borrador && borrador.cantidadKg !== undefined ? borrador : null;
        // Sugerencias: los productos y chacras ya registrados, para no escribir el mismo de otra forma.
        const [productos, chacras] = await Promise.all(['/api/lotes/productos', '/api/lotes/chacras']
            .map((ruta) => window.Api.pedir(ruta).catch(() => [])));
        let texto = null;
        if (b) {
            const faltan = [['productoLote', 'el producto'], ['cantidadKg', 'los kilos'],
                ['fechaCosecha', 'la fecha de cosecha'], ['chacraOrigen', 'la chacra']]
                .filter(([campo]) => b[campo] === null || b[campo] === undefined).map(([, nombre]) => nombre);
            texto = 'Revisa lo que se entendió antes de guardar.' + (faltan.length
                ? ' No se entendió ' + faltan.join(', ') + ': complétalo tú.' : '');
        }
        const creado = await window.Ui.panel({
            titulo: 'Registrar lote',
            texto: texto,
            textoEnviar: 'Registrar lote',
            campos: [
                {id: 'productoLote', etiqueta: 'Producto', tipo: 'texto', requerido: true, marcador: 'Palta Hass',
                    sugerencias: productos, valor: b && b.productoLote ? b.productoLote : undefined,
                    ayuda: productos.length ? 'Elige uno de la lista o escribe uno nuevo.' : null},
                {id: 'cantidadKg', etiqueta: 'Cantidad cosechada (kg)', tipo: 'numero', requerido: true,
                    valor: b && b.cantidadKg !== null ? String(b.cantidadKg) : undefined},
                {id: 'fechaCosecha', etiqueta: 'Fecha de cosecha', tipo: 'fecha', requerido: true, maximoFecha: hoy(),
                    valor: b && b.fechaCosecha ? b.fechaCosecha : hoy(),
                    validar: (v) => v > hoy() ? 'La fecha de cosecha no puede ser futura.' : null},
                {id: 'chacraOrigen', etiqueta: 'Chacra de origen', tipo: 'texto', requerido: true,
                    sugerencias: chacras, valor: b && b.chacraOrigen ? b.chacraOrigen : undefined,
                    ayuda: chacras.length ? 'Elige una de la lista o escribe una nueva.' : null}
            ],
            enviar: (v) => window.Api.pedir('/api/lotes', {metodo: 'POST', cuerpo: {
                productoLote: v.productoLote, cantidadKg: v.cantidadKg, fechaCosecha: v.fechaCosecha,
                chacraOrigen: v.chacraOrigen}})
        });
        if (creado) {
            window.Ui.aviso('Lote registrado');
            lista.cargar().catch((error) => window.Ui.errorDePagina(error.message));
        }
    }

    // IA: registrar un lote diciendo o escribiendo en palabras lo que se cosechó. El sistema lo entiende y abre el
    // formulario ya lleno; nada se guarda sin que la persona lo revise y pulse «Registrar lote».
    const Reconocimiento = window.SpeechRecognition || window.webkitSpeechRecognition;
    // Sin reconocimiento en el navegador (Firefox) o con uno que siempre falla (Brave no usa el servicio de voz de
    // Google), la página graba unos segundos y el servidor pasa el audio a texto con la IA.
    const puedeGrabar = Boolean(navigator.mediaDevices && navigator.mediaDevices.getUserMedia && window.MediaRecorder);
    const SEGUNDOS_MAXIMOS = 45;
    let reconocimientoFalla = Boolean(navigator.brave);

    function enBase64(blob) {
        return new Promise((resolver, rechazar) => {
            const lector = new FileReader();
            lector.onload = () => resolver(String(lector.result).split(',', 2)[1] || '');
            lector.onerror = () => rechazar(new Error('No se pudo leer la grabación.'));
            lector.readAsDataURL(blob);
        });
    }

    async function dictar() {
        const caja = el('div', 'dictado');
        const etiqueta = el('label', 'campo__etiqueta', 'Qué cosechaste');
        etiqueta.htmlFor = 'dictado-texto';
        const area = el('textarea', 'dictado__texto');
        area.id = 'dictado-texto';
        area.rows = 3;
        area.maxLength = 300;
        area.placeholder = '300 kilos de papa amarilla de la chacra Los Andes, cosechada ayer';
        const estado = el('p', 'suave dictado__estado');
        estado.setAttribute('aria-live', 'polite');
        caja.append(etiqueta, area);
        // escucha: lo que está oyendo ahora (reconocimiento o grabación), con stop() y abort().
        let escucha = null;
        let cerrado = false;
        const hablar = el('button', 'boton boton-secundario dictado__hablar', 'Hablar');
        hablar.type = 'button';
        hablar.setAttribute('aria-pressed', 'false');

        function oyendo(si) {
            hablar.textContent = si ? 'Detener' : 'Hablar';
            hablar.setAttribute('aria-pressed', si ? 'true' : 'false');
        }

        function agregar(texto) {
            const antes = area.value.trim();
            area.value = ((antes ? antes + ' ' : '') + texto.trim()).slice(0, area.maxLength);
        }

        function reconocer() {
            const reconocimiento = new Reconocimiento();
            reconocimiento.lang = 'es-PE';
            reconocimiento.interimResults = true;
            reconocimiento.maxAlternatives = 1;
            const antes = area.value.trim();
            let fallo = false;
            let pasarAGrabar = false;
            reconocimiento.onresult = (e) => {
                const dicho = Array.from(e.results).map((r) => r[0].transcript).join(' ');
                area.value = (antes ? antes + ' ' : '') + dicho.trim();
            };
            reconocimiento.onerror = (e) => {
                fallo = true;
                if (e.error === 'not-allowed') {
                    estado.textContent = 'El navegador no dio permiso para usar el micrófono. Puedes escribirlo.';
                } else if (e.error === 'network' || e.error === 'service-not-allowed' || e.error === 'language-not-supported') {
                    // El navegador no tiene servicio de voz: desde ahora se graba.
                    reconocimientoFalla = true;
                    pasarAGrabar = puedeGrabar;
                    estado.textContent = puedeGrabar ? '' : 'Este navegador no pasa la voz a texto. Escríbelo.';
                } else if (e.error === 'no-speech') {
                    estado.textContent = 'No se oyó nada. Acércate al micrófono e inténtalo otra vez.';
                } else if (e.error !== 'aborted') {
                    estado.textContent = 'No se pudo escuchar. Inténtalo otra vez o escríbelo.';
                }
            };
            reconocimiento.onend = () => {
                escucha = null;
                oyendo(false);
                if (pasarAGrabar && !cerrado) {
                    grabar();
                } else if (!fallo) {
                    estado.textContent = area.value.trim() ? 'Listo. Revisa el texto y pulsa «Entender».' : '';
                }
            };
            escucha = reconocimiento;
            estado.textContent = 'Escuchando… habla y pulsa «Detener» al terminar.';
            oyendo(true);
            reconocimiento.start();
        }

        async function grabar() {
            let flujo;
            try {
                flujo = await navigator.mediaDevices.getUserMedia({audio: true});
            } catch (error) {
                estado.textContent = error && error.name === 'NotAllowedError'
                    ? 'El navegador no dio permiso para usar el micrófono. Puedes escribirlo.'
                    : 'No se encontró un micrófono. Puedes escribirlo.';
                return;
            }
            if (cerrado) {
                flujo.getTracks().forEach((pista) => pista.stop());
                return;
            }
            const tipo = ['audio/webm;codecs=opus', 'audio/ogg;codecs=opus', 'audio/mp4']
                .find((t) => MediaRecorder.isTypeSupported(t)) || '';
            const opciones = {audioBitsPerSecond: 32000};
            if (tipo) {
                opciones.mimeType = tipo;
            }
            const grabadora = new MediaRecorder(flujo, opciones);
            const partes = [];
            let cancelada = false;
            grabadora.ondataavailable = (e) => {
                if (e.data && e.data.size) {
                    partes.push(e.data);
                }
            };
            const tope = setTimeout(() => grabadora.state !== 'inactive' && grabadora.stop(), SEGUNDOS_MAXIMOS * 1000);
            grabadora.onstop = async () => {
                clearTimeout(tope);
                flujo.getTracks().forEach((pista) => pista.stop());
                escucha = null;
                oyendo(false);
                if (cancelada || cerrado) {
                    return;
                }
                const audio = new Blob(partes, {type: grabadora.mimeType || tipo || 'audio/webm'});
                if (!audio.size) {
                    estado.textContent = 'No se grabó nada. Inténtalo otra vez o escríbelo.';
                    return;
                }
                estado.textContent = 'Pasando tu voz a texto…';
                hablar.disabled = true;
                try {
                    const r = await window.Api.pedir('/api/asistente/voz', {
                        metodo: 'POST', cuerpo: {audio: await enBase64(audio), tipo: audio.type}
                    });
                    agregar(r.texto);
                    estado.textContent = 'Listo. Revisa el texto y pulsa «Entender».';
                } catch (error) {
                    estado.textContent = (error && error.message) || 'No se pudo pasar tu voz a texto. Escríbelo.';
                } finally {
                    hablar.disabled = false;
                }
            };
            escucha = {
                stop: () => grabadora.state !== 'inactive' && grabadora.stop(),
                abort: () => {
                    cancelada = true;
                    if (grabadora.state !== 'inactive') {
                        grabadora.stop();
                    }
                }
            };
            estado.textContent = 'Grabando… di el producto, los kilos, la chacra y la fecha, y pulsa «Detener».';
            oyendo(true);
            grabadora.start();
        }

        const conVoz = Boolean(Reconocimiento) || puedeGrabar;
        if (conVoz) {
            hablar.addEventListener('click', () => {
                if (escucha) {
                    escucha.stop();
                    return;
                }
                if (Reconocimiento && !reconocimientoFalla) {
                    reconocer();
                } else {
                    grabar();
                }
            });
            caja.appendChild(hablar);
        }
        caja.appendChild(estado);
        const borrador = await window.Ui.panel({
            titulo: 'Registrar por voz o texto',
            texto: (conVoz ? 'Pulsa «Hablar» y dilo, o escríbelo' : 'Escríbelo') + ' como se lo dirías '
                + 'a alguien: producto, kilos, chacra y cuándo cosechaste. Después revisas los datos antes de guardar.',
            contenido: caja,
            textoEnviar: 'Entender',
            campos: [],
            enviar: () => {
                if (escucha) {
                    escucha.abort();
                }
                if (!area.value.trim()) {
                    return Promise.reject(new Error('Dicta o escribe qué cosechaste.'));
                }
                return window.Api.pedir('/api/asistente/lote', {metodo: 'POST', cuerpo: {texto: area.value}});
            }
        });
        cerrado = true;
        if (escucha) {
            escucha.abort();
        }
        if (borrador) {
            await registrar(borrador);
        }
    }

    // RFF-05: historial del lote.
    function bloqueHistorial(eventos) {
        const bloque = el('section', 'bloque');
        bloque.appendChild(el('h3', null, 'Historial'));
        const ul = el('ul', 'linea-tiempo');
        for (const e of eventos) {
            const li = el('li');
            li.append(el('strong', null, EVENTOS[e.tipoEvento] || e.tipoEvento),
                el('div', 'suave', e.descripcionEvento + ' · ' + e.usuarioEvento + ' · ' + window.Ui.fecha(e.fechaEvento)));
            ul.appendChild(li);
        }
        bloque.appendChild(ul);
        return bloque;
    }

    // RFF-06: muestra la cotización por destino y cuál conviene.
    function bloqueCotizacion(cotizacion, error) {
        const bloque = el('section', 'bloque');
        bloque.appendChild(el('h3', null, '¿A dónde conviene enviarlo?'));
        if (error) {
            bloque.appendChild(el('p', 'suave', error));
            return bloque;
        }
        if (cotizacion.opciones.length === 0) {
            const p = el('p', 'suave', 'Ningún destino tiene precio y flete cargados para este producto. ');
            const enlace = el('a', null, 'Cárgalos en Destinos');
            enlace.href = '/destinos.html';
            p.appendChild(enlace);
            bloque.appendChild(p);
        } else {
            const caja = el('div');
            // Para el Operador la API no manda flete ni ganancia: solo ve a dónde conviene enviarlo.
            const conDinero = cotizacion.opciones[0].gananciaNeta !== undefined;
            const columnas = [
                {titulo: 'Destino', clase: 'largo', valor: (o) => o.nombreDestino},
                {titulo: 'Precio/kg', valor: (o) => window.Ui.dinero(o.precioEsperadoPorKg)}
            ];
            if (conDinero) {
                columnas.push({titulo: 'Flete/kg', valor: (o) => window.Ui.dinero(o.costoFletePorKg)},
                    {titulo: 'Ganancia neta', valor: (o) => window.Ui.dinero(o.gananciaNeta)});
            }
            window.Ui.tabla(caja, columnas, cotizacion.opciones, {filaDestacada: (o) => o.conviene});
            bloque.appendChild(caja);
            bloque.appendChild(el('p', 'suave', conDinero
                ? 'La fila en verde es la que más te deja después del flete.'
                : 'La fila en verde es el destino que más conviene.'));
        }
        for (const omitido of cotizacion.destinosSinDatos || []) {
            bloque.appendChild(el('p', 'suave', omitido.nombreDestino + ': ' + (MOTIVOS[omitido.motivo] || omitido.motivo)));
        }
        return bloque;
    }

    async function verDetalle(lote) {
        const contenido = el('div');
        contenido.appendChild(el('p', 'suave', 'Cargando…'));
        const abierto = window.Ui.detalle({titulo: lote.productoLote + ' · ' + window.Ui.kilos(lote.cantidadKg)
                + ' · quedan ' + window.Ui.kilos(lote.kgDisponibles),
            contenido, ancho: true});
        try {
            const [eventos, cotizacion] = await Promise.all([
                window.Api.pedir('/api/lotes/' + lote.idLote + '/historial'),
                window.Api.pedir('/api/lotes/' + lote.idLote + '/cotizacion').catch((e) => ({error: e.message}))
            ]);
            contenido.replaceChildren(
                cotizacion.error ? bloqueCotizacion(null, cotizacion.error) : bloqueCotizacion(cotizacion),
                bloqueHistorial(eventos));
        } catch (error) {
            contenido.replaceChildren(el('p', 'aviso aviso--error', error.message));
        }
        await abierto;
    }

    let lotes = [];
    const filtros = window.Ui.barraFiltros($('barra-filtros'), [
        {id: 'texto', tipo: 'busqueda', etiqueta: 'Buscar', marcador: 'Producto o chacra…'},
        {id: 'estado', tipo: 'select', etiqueta: 'Estado',
            opciones: Object.entries(ESTADOS).map(([valor, [texto]]) => [valor, texto])},
        {id: 'producto', tipo: 'select', etiqueta: 'Producto'},
        {id: 'chacra', tipo: 'select', etiqueta: 'Chacra', todos: 'Todas'},
        {id: 'desde', tipo: 'fecha', etiqueta: 'Cosecha desde'},
        {id: 'hasta', tipo: 'fecha', etiqueta: 'Cosecha hasta'}
    ], pintar);

    function pintar() {
        const f = filtros.valores();
        const visibles = lotes.filter((l) => window.Ui.coincide(f.texto, l.productoLote, l.chacraOrigen)
            && (!f.estado || l.estadoLote === f.estado)
            && (!f.producto || l.productoLote === f.producto)
            && (!f.chacra || l.chacraOrigen === f.chacra)
            && window.Ui.entreFechas(l.fechaCosecha, f.desde, f.hasta));
        filtros.contar(visibles.length, lotes.length);
        const filtrando = Object.values(f).some(Boolean);
        window.Ui.tabla($('lista'), [
            {titulo: 'Producto', clase: 'largo', valor: (l) => l.productoLote},
            {titulo: 'Cantidad', clase: 'numero', valor: (l) => window.Ui.kilos(l.cantidadKg)},
            {titulo: 'Disponible', clase: 'numero', valor: (l) => window.Ui.kilos(l.kgDisponibles)},
            {titulo: 'Cosecha', valor: (l) => window.Ui.dia(l.fechaCosecha)},
            {titulo: 'Chacra', clase: 'largo', valor: (l) => l.chacraOrigen},
            {titulo: 'Estado', valor: (l) => window.Ui.etiqueta((ESTADOS[l.estadoLote] || [l.estadoLote])[0],
                (ESTADOS[l.estadoLote] || [])[1])}
        ], visibles, {
            vacio: filtrando
                ? {titulo: 'Ningún lote coincide', texto: 'Cambia la búsqueda o pulsa «Limpiar».'}
                : {titulo: 'Aún no hay lotes', texto: 'Registra tu primera cosecha para empezar a calcular ganancias.'},
            acciones: (l) => [window.Ui.boton('Ver detalle', 'boton-secundario', () => verDetalle(l))]
        });
    }

    const lista = {
        async cargar() {
            lotes = await window.Ui.cargarTodo('/api/lotes');
            filtros.opciones('producto', window.Ui.opcionesUnicas(lotes, (l) => l.productoLote));
            filtros.opciones('chacra', window.Ui.opcionesUnicas(lotes, (l) => l.chacraOrigen));
            pintar();
        }
    };

    async function cargar() {
        window.Ui.errorDePagina('');
        try {
            await lista.cargar();
        } catch (error) {
            window.Ui.errorDePagina(error.message);
        }
    }

    $('accion-principal').classList.remove('oculto');
    $('accion-dictar').classList.remove('oculto');
    $('accion-principal').addEventListener('click', () => registrar());
    $('accion-dictar').addEventListener('click', dictar);
    window.Ui.alReintentar(cargar);
    cargar();
})();
