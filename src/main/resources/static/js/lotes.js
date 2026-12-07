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
        let escucha = null;
        if (Reconocimiento) {
            const hablar = el('button', 'boton boton-secundario dictado__hablar', 'Hablar');
            hablar.type = 'button';
            hablar.setAttribute('aria-pressed', 'false');
            hablar.addEventListener('click', () => {
                if (escucha) {
                    escucha.stop();
                    return;
                }
                escucha = new Reconocimiento();
                escucha.lang = 'es-PE';
                escucha.interimResults = true;
                escucha.maxAlternatives = 1;
                const antes = area.value.trim();
                let fallo = false;
                escucha.onresult = (e) => {
                    const dicho = Array.from(e.results).map((r) => r[0].transcript).join(' ');
                    area.value = (antes ? antes + ' ' : '') + dicho.trim();
                };
                escucha.onerror = (e) => {
                    fallo = true;
                    estado.textContent = e.error === 'not-allowed' || e.error === 'service-not-allowed'
                        ? 'El navegador no dio permiso para usar el micrófono. Puedes escribirlo.'
                        : 'No se pudo escuchar. Inténtalo otra vez o escríbelo.';
                };
                escucha.onend = () => {
                    escucha = null;
                    hablar.textContent = 'Hablar';
                    hablar.setAttribute('aria-pressed', 'false');
                    if (!fallo) {
                        estado.textContent = area.value.trim() ? 'Listo. Revisa el texto y pulsa «Entender».' : '';
                    }
                };
                estado.textContent = 'Escuchando… habla y pulsa «Detener» al terminar.';
                hablar.textContent = 'Detener';
                hablar.setAttribute('aria-pressed', 'true');
                escucha.start();
            });
            caja.appendChild(hablar);
        }
        caja.appendChild(estado);
        const borrador = await window.Ui.panel({
            titulo: 'Registrar por voz o texto',
            texto: (Reconocimiento ? 'Pulsa «Hablar» y dilo, o escríbelo' : 'Escríbelo') + ' como se lo dirías '
                + 'a alguien: producto, kilos, chacra y cuándo cosechaste. Después revisas los datos antes de guardar.',
            contenido: caja,
            textoEnviar: 'Entender',
            campos: [],
            enviar: () => {
                if (escucha) {
                    escucha.stop();
                }
                if (!area.value.trim()) {
                    return Promise.reject(new Error('Dicta o escribe qué cosechaste.'));
                }
                return window.Api.pedir('/api/asistente/lote', {metodo: 'POST', cuerpo: {texto: area.value}});
            }
        });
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
