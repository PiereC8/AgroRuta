// RFF-08 y RFF-12: pantalla Envíos (despachar, salir en ruta, cancelar, registrar entrega y
// ver la liquidación).
'use strict';

(function () {
    if (!window.Estructura.montar({activo: 'envios', titulo: () => 'Envíos'})) {
        return;
    }

    const $ = (id) => document.getElementById(id);
    const el = window.Ui.el;
    const ESTADOS = {PROGRAMADO: ['Programado', 'espera'], EN_RUTA: ['En ruta', ''], ENTREGADO: ['Entregado', 'neutro'],
        CANCELADO: ['Cancelado', 'neutro']};
    const FILTROS = [['', 'Todos'], ['PROGRAMADO', 'Programados'], ['EN_RUTA', 'En ruta'], ['ENTREGADO', 'Entregados'],
        ['CANCELADO', 'Cancelados']];
    const ALERTAS = {GPS_DESACTIVADO: 'El conductor desactivó el GPS', DETENIDO: 'Lleva mucho tiempo detenido', RETRASO: 'Va con retraso',
        LLEGADA: 'Llegó al destino'};
    const REFRESCO_MAPA_MS = 15000;
    const TOLERANCIA_KG = 0.0005;

    let envios = [];
    let pedidos = [];
    let compradores = [];
    let destinos = [];
    let vehiculos = [];
    let transportistas = [];
    // Viajes que el bot de Telegram mandó al conductor, por N.º de envío (con la hora en que pulsó «Recibido»).
    let avisosTelegram = new Map();
    let filtro = '';
    let climaActivo = false;

    const pedidoDe = (id) => pedidos.find((p) => p.idPedido === id);
    const compradorDe = (id) => (compradores.find((c) => c.idComprador === id) || {}).nombreComprador || '—';
    const destinoDe = (id) => (destinos.find((d) => d.idDestinoVenta === id) || {}).nombreDestino || '—';
    const transportistaDe = (id) => transportistas.find((t) => t.idTransportista === id);
    const placaDe = (id) => (vehiculos.find((v) => v.idVehiculo === id) || {}).placaVehiculo || '—';

    function resumenPedido(envio) {
        const p = pedidoDe(envio.idPedido);
        return p ? 'Pedido ' + p.idPedido + ' · ' + compradorDe(p.idComprador) : 'Pedido ' + envio.idPedido;
    }

    function novedad(e) {
        if (e.estadoEnvio === 'CANCELADO') {
            return e.fechaSalida ? 'Cancelado después de salir ' + window.Ui.fecha(e.fechaSalida)
                : 'Cancelado antes de salir';
        }
        if (e.estadoEnvio === 'ENTREGADO') {
            return 'Entregado ' + window.Ui.fecha(e.fechaEntrega);
        }
        if (e.estadoEnvio === 'EN_RUTA') {
            const salio = 'Salió ' + window.Ui.fecha(e.fechaSalida);
            if (!e.sinSenal) {
                return salio;
            }
            // Alerta calculada por el servidor: el conductor dejó de mandar su posición. Va en su propia línea.
            const celda = el('span', 'novedad');
            celda.append(el('span', null, salio), window.Ui.etiqueta(e.sinSenal, 'error'));
            return celda;
        }
        const programado = 'Programado ' + window.Ui.fecha(e.fechaProgramada);
        const aviso = avisosTelegram.get(e.idEnvio);
        if (!aviso) {
            return programado;
        }
        const celda = el('span', 'novedad');
        celda.append(el('span', null, programado), aviso.fechaRecibido
            ? window.Ui.etiqueta('Telegram: recibido ' + window.Ui.fecha(aviso.fechaRecibido), '')
            : aviso.sinConfirmar ? window.Ui.etiqueta('Telegram: sin confirmar', 'espera')
                : window.Ui.etiqueta('Telegram: enviado', 'neutro'));
        return celda;
    }

    // Integración (2): qué impide salir con este vehículo según lo último revisado (SOAT y licencia del conductor).
    // Es solo un aviso para no tener que intentarlo: el servidor vuelve a revisarlo al despachar.
    function vencidosDe(v) {
        const conductor = transportistas.find((t) => t.idTransportista === v.idTransportista);
        const vencidos = [];
        if (v.soat && v.soat.situacion === 'VENCIDO') {
            vencidos.push({corto: 'SOAT vencido', mensaje: v.soat.mensaje});
        }
        if (conductor && conductor.licencia && conductor.licencia.situacion === 'VENCIDO') {
            vencidos.push({corto: 'licencia vencida',
                mensaje: conductor.licencia.mensaje.replace(/^La licencia/, 'La licencia del conductor')});
        }
        return vencidos;
    }

    function textoVehiculo(v) {
        const vencidos = vencidosDe(v);
        const porVencer = v.soat && v.soat.situacion === 'POR_VENCER' ? ' · SOAT por vencer' : '';
        return v.placaVehiculo + ' · carga ' + window.Ui.kilos(v.capacidadKg)
            + (vencidos.length ? ' · ⚠ ' + vencidos.map((x) => x.corto).join(' y ') : porVencer);
    }

    // RFF-08: elegir pedido y vehículo y despachar.
    async function despachar() {
        const libres = pedidos.filter((p) => p.estadoPedido === 'PENDIENTE');
        const ocupados = new Set(envios.filter((e) => e.estadoEnvio === 'PROGRAMADO' || e.estadoEnvio === 'EN_RUTA')
            .map((e) => e.idVehiculo));
        // Primero los que pueden salir; los que tienen algo vencido, al final.
        const disponibles = vehiculos.filter((v) => !ocupados.has(v.idVehiculo))
            .sort((a, b) => (vencidosDe(a).length > 0) - (vencidosDe(b).length > 0));
        if (libres.length === 0) {
            return avisarFalta('No hay pedidos por despachar', 'Registra un pedido en la sección Pedidos.');
        }
        if (disponibles.length === 0) {
            return avisarFalta('No hay vehículos libres',
                'Todos tus vehículos están en un envío. Espera a que terminen o registra otro en Transporte.');
        }
        const creado = await window.Ui.panel({
            titulo: 'Despachar un pedido',
            textoEnviar: 'Despachar',
            campos: [
                {id: 'idPedido', etiqueta: 'Pedido', tipo: 'select', requerido: true,
                    opciones: libres.map((p) => ({valor: p.idPedido, texto: 'Pedido ' + p.idPedido + ' · '
                        + compradorDe(p.idComprador) + ' · ' + window.Ui.kilos(p.cantidadKg)}))},
                {id: 'idVehiculo', etiqueta: 'Vehículo', tipo: 'select', requerido: true,
                    ayuda: 'Solo aparecen los vehículos que no están en un envío. Los marcados con ⚠ tienen el SOAT '
                        + 'o la licencia del conductor vencidos y no pueden salir.',
                    opciones: disponibles.map((v) => ({valor: v.idVehiculo, texto: textoVehiculo(v)})),
                    validar: (valor, todos) => {
                        const p = libres.find((x) => String(x.idPedido) === todos.idPedido);
                        const v = disponibles.find((x) => String(x.idVehiculo) === valor);
                        const vencidos = v ? vencidosDe(v) : [];
                        if (vencidos.length) {
                            return 'No puede salir: ' + vencidos.map((x) => x.mensaje).join(' ')
                                + ' Elige otro vehículo o, si ya se renovó, vuelve a revisarlo en Transporte.';
                        }
                        return p && v && p.cantidadKg > v.capacidadKg
                            ? 'El pedido pesa ' + window.Ui.kilos(p.cantidadKg) + ' y este vehículo solo carga '
                            + window.Ui.kilos(v.capacidadKg) + '.' : null;
                    }}
            ],
            enviar: (v) => window.Api.pedir('/api/envios', {metodo: 'POST',
                cuerpo: {idPedido: Number(v.idPedido), idVehiculo: Number(v.idVehiculo)}})
        });
        if (creado) {
            cargar();
            // RF-14 y RF-21 (RFF-09): el servidor ya armó los enlaces; aquí solo se muestran.
            await avisosDelDespacho(creado);
        }
    }

    // RF-21 / RFF-09: enlace del conductor por WhatsApp. No usa ninguna API: wa.me abre WhatsApp con el mensaje escrito.
    // wa.me pide el número con código de país y solo dígitos. Un celular peruano de 9 dígitos se completa con 51.
    function numeroWhatsapp(telefono) {
        let digitos = String(telefono || '').replace(/\D/g, '').replace(/^00/, '');
        if (digitos.length === 9 && digitos.startsWith('9')) {
            digitos = '51' + digitos;
        }
        return digitos.length >= 8 ? digitos : null;
    }

    // Arma el botón «Enviar por WhatsApp»; si el teléfono no sirve devuelve null y se usa el QR.
    function botonWhatsapp(url, nombre, telefono, idEnvio) {
        const numero = numeroWhatsapp(telefono);
        if (!numero) {
            return null;
        }
        const mensaje = 'Hola' + (nombre ? ' ' + nombre : '') + ', este es tu enlace de AgroRuta para el envío '
            + idEnvio + '. Ábrelo en tu celular, pulsa «Acepto y comenzar» y deja la pantalla encendida durante '
            + 'la ruta:\n' + url;
        const a = el('a', 'boton boton-ancho boton--grande', 'Enviar por WhatsApp a ' + (nombre || telefono));
        a.href = 'https://wa.me/' + numero + '?text=' + encodeURIComponent(mensaje);
        a.target = '_blank';
        a.rel = 'noopener';
        return a;
    }

    // Tras despachar: el enlace del conductor sale por WhatsApp con un toque y el del comprador ya se fue por correo.
    // Ventana con dos bloques: Conductor (WhatsApp, o QR si no hay teléfono) y Comprador (a qué correo se avisó).
    async function avisosDelDespacho(r) {
        const contenido = el('div');
        if (!r.urlConductor) {
            contenido.appendChild(el('p', null, 'No se pudo preparar el enlace del conductor. Pulsa «Enlaces» en '
                + 'el envío ' + r.idEnvio + ' para generarlo.'));
        } else {
            const caja = el('section', 'bloque');
            caja.appendChild(el('h3', null, 'Conductor'));
            const whatsapp = botonWhatsapp(r.urlConductor, r.nombreTransportista, r.telefonoTransportista, r.idEnvio);
            if (r.enviadoPorTelegram) {
                // Ya le llegó por Telegram; WhatsApp queda solo por si no lo ve.
                caja.append(el('p', null, 'Le enviamos el viaje por Telegram a ' + (r.nombreTransportista || 'el conductor')
                    + '. Cuando lo vea pulsará «Recibido» y lo verás en la lista de envíos.'));
                if (whatsapp) {
                    whatsapp.className = 'boton boton-secundario boton-ancho';
                    caja.append(el('p', 'suave', 'Si no lo ve en unos minutos, también puedes mandárselo por WhatsApp:'),
                        whatsapp);
                }
            } else if (whatsapp) {
                caja.append(el('p', 'suave', 'Se abre WhatsApp con el mensaje y el enlace listos; solo pulsa enviar.'),
                    whatsapp);
            } else {
                caja.append(el('p', 'suave', 'El transportista no tiene teléfono registrado (agrégalo en Transporte '
                    + 'para enviarlo por WhatsApp la próxima vez). Por ahora, que escanee este código:'),
                    window.Ui.codigoQr(r.urlConductor, 'Código para el conductor'),
                    window.Ui.campoCopiable('Enlace del conductor', r.urlConductor));
            }
            contenido.appendChild(caja);
        }
        const comprador = el('section', 'bloque');
        comprador.append(el('h3', null, 'Comprador'), el('p', 'suave', r.correoComprador
            ? 'Le enviamos a ' + r.correoComprador + ' el enlace para seguir su pedido en el mapa.'
            : 'El comprador no tiene correo registrado, así que no se le avisó. Agrégalo en Compradores o '
            + 'genera su enlace con el botón «Enlaces».'));
        contenido.appendChild(comprador);
        await window.Ui.detalle({titulo: 'Envío ' + r.idEnvio + ' programado', contenido});
    }

    async function avisarFalta(titulo, texto) {
        await window.Ui.detalle({titulo, texto, contenido: el('span')});
    }

    // RFF-08: marcar que el envío salió en ruta.
    async function iniciarRuta(envio) {
        const acepto = await window.Ui.confirmar({
            titulo: 'Iniciar la ruta del envío ' + envio.idEnvio,
            texto: 'El vehículo ' + placaDe(envio.idVehiculo) + ' sale hacia ' + destinoDe((pedidoDe(envio.idPedido) || {}).idDestinoVenta)
                + '. Desde este momento se puede seguir en el mapa.',
            textoAceptar: 'Iniciar ruta',
            enviar: () => window.Api.pedir('/api/envios/' + envio.idEnvio + '/salida', {metodo: 'POST'})
        });
        if (acepto) {
            window.Ui.aviso('El envío salió en ruta');
            cargar();
        }
    }

    function cifra(titulo, valor, clase) {
        const t = el('div', 'tarjeta');
        t.append(el('div', 'tarjeta__titulo', titulo), el('div', 'cifra ' + (clase || ''), valor));
        return t;
    }

    // RFF-12: muestra ganancia real, esperada, flete y pérdida.
    function mostrarLiquidacion(l) {
        const contenido = el('div');
        const cifras = el('div', 'cifras-liquidacion');
        cifras.append(cifra('Ingreso real', window.Ui.dinero(l.ingresoReal)));
        // Para el Operador la API no manda flete, ganancia ni pérdida.
        if (l.gananciaReal !== undefined) {
            cifras.append(cifra('Flete', window.Ui.dinero(l.costoFleteTotal)),
                cifra('Ganancia real', window.Ui.dinero(l.gananciaReal)),
                cifra('Ganancia esperada', window.Ui.dinero(l.gananciaEsperada)));
        }
        contenido.appendChild(cifras);
        if (l.perdidaPorMermaYRechazo !== undefined) {
            const perdida = el('p', null, 'Pérdida por merma y rechazo: ');
            perdida.appendChild(el('strong', 'dato-perdida', window.Ui.dinero(l.perdidaPorMermaYRechazo)));
            contenido.appendChild(perdida);
        }
        contenido.append(el('p', 'suave', 'Despachado ' + window.Ui.kilos(l.cantidadDespachadaKg)
            + ' · recibido ' + window.Ui.kilos(l.cantidadRecibidaKg) + ' · merma ' + window.Ui.kilos(l.mermaKg)
            + ' · rechazo ' + window.Ui.kilos(l.rechazoKg)));
        return window.Ui.detalle({titulo: 'Liquidación del envío ' + l.idEnvio, contenido});
    }

    // Sin liquidación previa registra la entrega; con ella, la corrige (solo mientras no haya un pago).
    // RFF-12: registrar lo recibido, la merma y el rechazo.
    async function registrarEntrega(envio, previa) {
        const corregir = Boolean(previa);
        const pedido = pedidoDe(envio.idPedido);
        const despachado = pedido ? Number(pedido.cantidadKg) : 0;
        const suma = (v) => (v.cantidadRecibidaKg || 0) + (v.mermaKg || 0) + (v.rechazoKg || 0);
        const p = previa || {};
        const liquidacion = await window.Ui.panel({
            titulo: corregir ? 'Corregir la entrega' : 'Registrar la entrega',
            texto: (corregir ? 'Corrige las cantidades si te equivocaste al registrarlas. La liquidación se vuelve a '
                + 'calcular con el mismo flete y la misma fecha. Ya no se puede corregir si hay un pago aprobado o en '
                + 'curso. ' : '')
                + 'Se despacharon ' + window.Ui.kilos(despachado) + '. Cuenta cuánto llegó bien, cuánto se perdió en el '
                + 'camino y cuánto rechazó el comprador. Entre los tres deben sumar lo despachado.',
            textoEnviar: corregir ? 'Guardar corrección' : 'Registrar entrega',
            campos: [
                {id: 'cantidadRecibidaKg', etiqueta: 'Llegó bien (kg)', tipo: 'numero', requerido: true, permiteCero: true,
                    valor: p.cantidadRecibidaKg},
                {id: 'mermaKg', etiqueta: 'Merma en el camino (kg)', tipo: 'numero', requerido: true, permiteCero: true,
                    valor: p.mermaKg},
                {id: 'rechazoKg', etiqueta: 'Rechazado por el comprador (kg)', tipo: 'numero', requerido: true,
                    permiteCero: true, valor: p.rechazoKg,
                    validar: (_, todos) => Math.abs(suma(todos) - despachado) > TOLERANCIA_KG
                        ? 'Entre lo que llegó, la merma y el rechazo deben sumar ' + window.Ui.kilos(despachado)
                        + ' (ahora suman ' + window.Ui.kilos(Math.round(suma(todos) * 1000) / 1000) + ').' : null}
            ],
            nota: (v) => {
                if (v.cantidadRecibidaKg === null && v.mermaKg === null && v.rechazoKg === null) {
                    return '';
                }
                const resto = Math.round((despachado - suma(v)) * 1000) / 1000;
                if (Math.abs(resto) <= TOLERANCIA_KG) {
                    return 'Todo cuadra: ' + window.Ui.kilos(despachado) + ' explicados.';
                }
                return resto > 0 ? 'Faltan ' + window.Ui.kilos(resto) + ' por explicar.'
                    : 'Te pasas por ' + window.Ui.kilos(-resto) + '.';
            },
            enviar: (v) => window.Api.pedir('/api/envios/' + envio.idEnvio + '/entrega', {metodo: corregir ? 'PUT' : 'POST', cuerpo: {
                cantidadRecibidaKg: v.cantidadRecibidaKg || 0, mermaKg: v.mermaKg || 0, rechazoKg: v.rechazoKg || 0}})
        });
        if (liquidacion) {
            cargar();
            await mostrarLiquidacion(liquidacion);
        }
    }

    // RFF-12: corregir la entrega (si aún no se cobró).
    async function corregirEntrega(envio) {
        try {
            const previa = await window.Api.pedir('/api/envios/' + envio.idEnvio + '/liquidacion');
            await registrarEntrega(envio, previa);
        } catch (error) {
            window.Ui.aviso(error.message, 'error');
        }
    }

    // Motivos para cancelar un envío que ya salió. Si la carga se perdió no se cancela: se registra como merma.
    const MOTIVOS_CANCELACION = [
        {valor: 'PERDIDA', texto: 'La carga se perdió o se dañó en el camino'},
        {valor: 'Falla del vehículo', texto: 'Falla del vehículo'},
        {valor: 'El comprador anuló la compra', texto: 'El comprador anuló la compra'},
        {valor: 'OTRO', texto: 'Otro motivo'}
    ];

    // RFF-08: cancelar el envío antes de la entrega. Si ya salió, el motivo es obligatorio.
    async function cancelarEnvio(envio) {
        const enRuta = envio.estadoEnvio === 'EN_RUTA';
        const explicacion = 'El envío queda cancelado, el vehículo queda libre y el pedido vuelve a «pendiente de '
            + 'despacho» para mandarlo en otro vehículo; sus kilos siguen reservados para ese pedido. Los enlaces del '
            + 'conductor y del comprador dejan de funcionar.';
        const cancelar = (motivo) => window.Api.pedir('/api/envios/' + envio.idEnvio + '/cancelar',
            {metodo: 'POST', cuerpo: {motivo}});
        let acepto;
        if (enRuta) {
            const respuesta = await window.Ui.panel({
                titulo: 'Cancelar el envío ' + envio.idEnvio,
                texto: 'El vehículo ' + placaDe(envio.idVehiculo) + ' ya salió: indica por qué se cancela. '
                    + explicacion + ' Si la carga se perdió, no se cancela: se registra la entrega con esos kilos '
                    + 'como merma.',
                textoEnviar: 'Continuar',
                campos: [
                    {id: 'causa', etiqueta: 'Motivo', tipo: 'select', requerido: true, opciones: MOTIVOS_CANCELACION},
                    {id: 'detalle', etiqueta: 'Detalle', marcador: 'Qué pasó',
                        validar: (texto, todos) => todos.causa === 'OTRO' && !texto
                            ? 'Escribe el motivo.' : texto.length > 200 ? 'Hasta 200 caracteres.' : null}
                ],
                enviar: async (v) => {
                    if (v.causa === 'PERDIDA') {
                        return {registrarMerma: true};
                    }
                    const motivo = v.causa === 'OTRO' ? v.detalle : v.causa + (v.detalle ? ': ' + v.detalle : '');
                    return cancelar(motivo);
                }
            });
            if (respuesta && respuesta.registrarMerma) {
                await registrarEntrega(envio);
                return;
            }
            acepto = respuesta !== null;
        } else {
            acepto = await window.Ui.confirmar({
                titulo: 'Cancelar el envío ' + envio.idEnvio,
                texto: explicacion,
                textoAceptar: 'Cancelar envío',
                enviar: () => cancelar(null)
            });
        }
        if (acepto) {
            window.Ui.aviso('Envío cancelado: el pedido puede despacharse de nuevo');
            cargar();
        }
    }

    async function verLiquidacion(envio) {
        try {
            await mostrarLiquidacion(await window.Api.pedir('/api/envios/' + envio.idEnvio + '/liquidacion'));
        } catch (error) {
            window.Ui.aviso(error.message, 'error');
        }
    }

    // RFF-09: al abrir «Enlaces» se muestra el enlace vigente con su QR (el servidor lo guarda cifrado), sin generar
    // otro: abrir esta ventana no corta a nadie. Solo queda el botón para generar uno nuevo.
    function seccionEnlace(envio, tipo, titulo, explicacion, descripcionQr, vigente) {
        const caja = el('section', 'bloque');
        caja.append(el('h3', null, titulo), el('p', 'suave', explicacion));
        const resultado = el('div');

        function mostrar(ruta, vence) {
            const url = window.location.origin + ruta;
            const t = tipo === 'CONDUCTOR' ? transportistaDe(envio.idTransportista) : null;
            const whatsapp = t ? botonWhatsapp(url, t.nombreTransportista, t.telefonoTransportista,
                envio.idEnvio) : null;
            resultado.replaceChildren(...(whatsapp ? [whatsapp] : []),
                window.Ui.campoCopiable('Enlace', url),
                window.Ui.codigoQr(url, descripcionQr),
                el('p', 'suave', 'Vence el ' + window.Ui.fecha(vence)),
                el('p', 'suave', 'Quien tenga el enlace puede verlo, sin contraseña: envíalo solo a quien corresponde.'));
            boton.textContent = 'Generar otro enlace (este dejará de funcionar)';
        }

        const boton = window.Ui.boton('Generar ' + titulo.toLowerCase(), 'boton-secundario', async () => {
            if (vigente && vigente.ruta && !window.confirm('El enlace actual dejará de funcionar y habrá que enviar '
                + 'el nuevo. ¿Generar otro?')) {
                return;
            }
            boton.disabled = true;
            try {
                const r = await window.Api.pedir('/api/envios/' + envio.idEnvio + '/enlaces?tipo=' + tipo,
                    {metodo: 'POST'});
                vigente = {ruta: tipo === 'CONDUCTOR' ? r.rutaConductor : r.rutaComprador, vence: r.fechaExpiracion};
                mostrar(vigente.ruta, vigente.vence);
                window.Ui.aviso('Enlace nuevo generado: envíaselo de nuevo');
            } catch (error) {
                window.Ui.aviso(error.message, 'error');
            } finally {
                boton.disabled = false;
            }
        });
        if (vigente && vigente.ruta) {
            mostrar(vigente.ruta, vigente.vence);
        }
        caja.append(resultado, boton);
        return caja;
    }

    async function verEnlaces(envio) {
        // Los enlaces vigentes; si no se pueden traer, se ofrece generarlos como antes.
        let vigentes = {};
        try {
            vigentes = await window.Api.pedir('/api/envios/' + envio.idEnvio + '/enlaces') || {};
        } catch (error) {
            vigentes = {};
        }
        const contenido = el('div');
        if (envio.estadoEnvio !== 'ENTREGADO') {
            contenido.appendChild(seccionEnlace(envio, 'CONDUCTOR', 'Enlace del conductor',
                'Para que el conductor comparta su ubicación desde su celular.',
                'Pídele al conductor que escanee este código con la cámara de su celular',
                {ruta: vigentes.rutaConductor, vence: vigentes.venceConductor}));
        }
        contenido.appendChild(seccionEnlace(envio, 'COMPRADOR', 'Enlace del comprador',
            'Para que el comprador siga su pedido en el mapa. Generar uno nuevo no afecta al conductor.',
            'Código para el comprador, si prefiere escanearlo',
            {ruta: vigentes.rutaComprador, vence: vigentes.venceComprador}));
        await window.Ui.detalle({titulo: 'Enlaces del envío ' + envio.idEnvio, contenido, ancho: true});
    }

    // Avisos de SENAMHI que cruza el envío. El clima es un extra: si falla, el resto de la pantalla sigue igual.
    async function pintarClima(caja, envio) {
        try {
            window.Clima.pintar(caja, await window.Api.pedir('/api/envios/' + envio.idEnvio + '/clima'));
        } catch (error) {
            caja.replaceChildren(el('p', 'suave', 'No se pudo revisar el clima: ' + error.message));
        }
    }

    // El botón «Clima» solo se muestra si el servicio está conectado; se pregunta una vez con cualquier programado.
    async function revisarSiHayClima() {
        const programado = envios.find((e) => e.estadoEnvio === 'PROGRAMADO');
        if (climaActivo || !programado) {
            return;
        }
        try {
            const datos = await window.Api.pedir('/api/envios/' + programado.idEnvio + '/clima');
            climaActivo = datos.estado !== 'DESACTIVADO';
        } catch (error) {
            climaActivo = false;
        }
        if (climaActivo) {
            pintar();
        }
    }

    async function verClima(envio) {
        const contenido = el('div');
        contenido.appendChild(el('p', 'suave', 'Revisando los avisos de SENAMHI…'));
        const cerrado = window.Ui.detalle({titulo: 'Clima del envío ' + envio.idEnvio, contenido});
        await pintarClima(contenido, envio);
        await cerrado;
    }

    async function verMapa(envio) {
        const contenido = el('div');
        const resumen = el('p', 'bloque');
        const mapa = el('div', 'mapa');
        const alertas = el('div', 'bloque');
        const clima = el('div', 'bloque');
        contenido.append(resumen, mapa, clima, alertas);
        let temporizador = null;
        let vista = null;
        const marcas = {destino: null, trazo: null};
        let capa = null;
        let ultimo = null;
        let desfaseMs = 0;

        function iconos(clase, tamano) {
            return L.divIcon({className: '', html: '<div class="' + clase + '"></div>', iconSize: [tamano, tamano]});
        }

        function textoEta(s, sim) {
            if (sim && sim.llegadaMs != null) {
                const minutos = Math.max(1, Math.round((sim.llegadaMs - (Date.now() + desfaseMs)) / 60000));
                return 'hacia las ' + new Date(sim.llegadaMs).toLocaleTimeString([], {hour: '2-digit', minute: '2-digit'})
                    + ' (en unos ' + minutos + ' min)' + (sim.estimado ? ', estimado' : '');
            }
            if (s.etaMinutos === null || s.etaMinutos === undefined) {
                return 'sin calcular';
            }
            return s.etaMinutos < 1 ? 'menos de 1 minuto' : s.etaMinutos + ' min';
        }

        // Se repinta cada segundo con la hora del servidor: sin señal el vehículo sigue avanzando, como estimación.
        function pintarSimulacion() {
            if (!ultimo || !capa) {
                return;
            }
            const s = ultimo;
            const sim = capa.pintar(Date.now() + desfaseMs);
            let ubicacion = ' · Aún no hay posición del conductor';
            if (s.ultimaPosicion) {
                ubicacion = ' · Última ubicación real: ' + window.Ui.fecha(s.ultimaPosicion.fechaPosicion)
                    + (sim && sim.estimado ? ' · Sin señal: la posición del mapa es una estimación por la ruta' : '');
            }
            resumen.textContent = 'Hacia ' + (s.nombreDestino || '—') + (s.ciudadDestino ? ' (' + s.ciudadDestino + ')' : '')
                + ' · Llegada estimada: ' + textoEta(s, sim) + ubicacion;
        }

        async function actualizar() {
            try {
                const [s, listaAlertas] = await Promise.all([
                    window.Api.pedir('/api/envios/' + envio.idEnvio + '/seguimiento'),
                    window.Api.pedir('/api/envios/' + envio.idEnvio + '/alertas')]);
                ultimo = s;
                desfaseMs = Date.parse(s.ahora) - Date.now();
                const rutaCambio = capa.fijarRuta(s.ruta, s.velocidadKmh);
                capa.activar(s.estadoEnvio === 'EN_RUTA');
                if (s.ultimaPosicion) {
                    capa.fijarPosicion(s.ultimaPosicion.latitud, s.ultimaPosicion.longitud,
                        Date.parse(s.ultimaPosicion.fechaPosicion));
                }
                const puntos = [];
                if (s.latitudDestino !== null && s.latitudDestino !== undefined) {
                    const punto = [s.latitudDestino, s.longitudDestino];
                    puntos.push(punto);
                    if (!marcas.destino) {
                        marcas.destino = L.marker(punto, {icon: iconos('marcador-destino', 16)}).addTo(vista);
                    }
                }
                if (s.ultimaPosicion) {
                    puntos.push([s.ultimaPosicion.latitud, s.ultimaPosicion.longitud]);
                }
                if (marcas.trazo) {
                    marcas.trazo.remove();
                    marcas.trazo = null;
                }
                // Con ruta, el camino que falta (que se va borrando) reemplaza al recorrido ya hecho.
                if (!capa.tieneRuta() && (s.trazoReciente || []).length > 1) {
                    marcas.trazo = L.polyline(s.trazoReciente.map((p) => [p.latitud, p.longitud]),
                        {color: '#1E7F4B', weight: 4}).addTo(vista);
                }
                if ((!vista.encuadrado || rutaCambio) && (puntos.length > 0 || capa.limites())) {
                    if (capa.limites()) {
                        vista.fitBounds(capa.limites(), {padding: [40, 40], maxZoom: 14});
                    } else {
                        vista.fitBounds(puntos, {padding: [40, 40], maxZoom: 14});
                    }
                    vista.encuadrado = true;
                }
                pintarSimulacion();
                alertas.replaceChildren();
                if (listaAlertas.length > 0) {
                    alertas.appendChild(el('h3', null, 'Alertas'));
                    for (const a of listaAlertas) {
                        alertas.appendChild(el('p', 'aviso aviso--atencion', a.tipoAlerta === 'SIN_SENAL'
                            ? a.descripcionAlerta
                            : (ALERTAS[a.tipoAlerta] || a.tipoAlerta) + ' · ' + window.Ui.fecha(a.fechaAlerta)));
                    }
                }
            } catch (error) {
                resumen.textContent = error.message;
            }
        }

        const cerrado = window.Ui.detalle({titulo: 'Envío ' + envio.idEnvio + ' en el mapa', contenido, ancho: true});
        vista = L.map(mapa).setView([-12.05, -77.04], 6);
        window.MapaPeru.capaBase(vista, {maxZoom: 18, attribution: '&copy; OpenStreetMap'});
        window.MapaPeru.limitar(vista);
        setTimeout(() => vista.invalidateSize(), 300);
        capa = new window.RutaSimulada.Capa(vista);
        await actualizar();
        pintarClima(clima, envio);
        let reloj = null;
        if (envio.estadoEnvio === 'EN_RUTA') {
            temporizador = setInterval(actualizar, REFRESCO_MAPA_MS);
            reloj = setInterval(pintarSimulacion, 1000);
        }
        await cerrado;
        clearInterval(temporizador);
        clearInterval(reloj);
        vista.remove();
    }

    function acciones(e) {
        const botones = [];
        if (e.estadoEnvio === 'PROGRAMADO') {
            botones.push(window.Ui.boton('Iniciar ruta', '', () => iniciarRuta(e)));
            if (climaActivo) {
                botones.push(window.Ui.boton('Clima', 'boton-secundario', () => verClima(e)));
            }
        }
        if (e.estadoEnvio === 'EN_RUTA') {
            botones.push(window.Ui.boton('Registrar entrega', '', () => registrarEntrega(e)));
            botones.push(window.Ui.boton('Mapa', 'boton-secundario', () => verMapa(e)));
        }
        if (e.estadoEnvio === 'ENTREGADO') {
            botones.push(window.Ui.boton('Ver liquidación', '', () => verLiquidacion(e)));
            botones.push(window.Ui.boton('Corregir entrega', 'boton-secundario', () => corregirEntrega(e)));
        }
        if (e.estadoEnvio !== 'CANCELADO') {
            botones.push(window.Ui.boton('Enlaces', 'boton-secundario', () => verEnlaces(e)));
        }
        if (e.estadoEnvio === 'PROGRAMADO' || e.estadoEnvio === 'EN_RUTA') {
            botones.push(window.Ui.boton('Cancelar envío', 'boton-secundario', () => cancelarEnvio(e)));
        }
        return botones;
    }

    const barra = window.Ui.barraFiltros($('barra-filtros'), [
        {id: 'texto', tipo: 'busqueda', etiqueta: 'Buscar', marcador: 'N.º, comprador, destino o placa…'},
        {id: 'destino', tipo: 'select', etiqueta: 'Destino'},
        {id: 'comprador', tipo: 'select', etiqueta: 'Comprador'},
        {id: 'vehiculo', tipo: 'select', etiqueta: 'Vehículo'},
        {id: 'desde', tipo: 'fecha', etiqueta: 'Desde'},
        {id: 'hasta', tipo: 'fecha', etiqueta: 'Hasta'}
    ], pintar);

    const destinoDeEnvio = (e) => (pedidoDe(e.idPedido) || {}).idDestinoVenta;
    const compradorDeEnvio = (e) => (pedidoDe(e.idPedido) || {}).idComprador;
    const fechaDeEnvio = (e) => e.fechaEntrega || e.fechaSalida || e.fechaProgramada;

    function pintar() {
        const f = barra.valores();
        const visibles = envios.filter((e) => (!filtro || e.estadoEnvio === filtro)
            && window.Ui.coincide(f.texto, e.idEnvio, e.idPedido, compradorDe(compradorDeEnvio(e)),
                destinoDe(destinoDeEnvio(e)), placaDe(e.idVehiculo))
            && (!f.destino || String(destinoDeEnvio(e)) === f.destino)
            && (!f.comprador || String(compradorDeEnvio(e)) === f.comprador)
            && (!f.vehiculo || String(e.idVehiculo) === f.vehiculo)
            && window.Ui.entreFechas(fechaDeEnvio(e), f.desde, f.hasta));
        barra.contar(visibles.length, envios.length);
        const filtrando = filtro || Object.values(f).some(Boolean);
        window.Ui.tabla($('lista'), [
            {titulo: 'N.º', valor: (e) => e.idEnvio},
            {titulo: 'Pedido', clase: 'largo angosto', valor: resumenPedido},
            {titulo: 'Destino', clase: 'largo angosto', valor: (e) => destinoDe(destinoDeEnvio(e))},
            {titulo: 'Vehículo', valor: (e) => placaDe(e.idVehiculo)},
            {titulo: 'Estado', valor: (e) => window.Ui.etiqueta(ESTADOS[e.estadoEnvio][0], ESTADOS[e.estadoEnvio][1])},
            {titulo: 'Novedad', clase: 'largo angosto', valor: novedad}
        ], visibles, {
            vacio: {titulo: filtrando ? 'Ningún envío coincide' : 'Aún no hay envíos',
                texto: filtrando ? 'Cambia el filtro o pulsa «Limpiar».' : 'Despacha un pedido para empezar.'},
            acciones
        });
    }

    function pintarFiltros() {
        const caja = $('filtros');
        caja.replaceChildren();
        for (const [valor, texto] of FILTROS) {
            const b = el('button', 'filtro', texto);
            b.type = 'button';
            b.setAttribute('aria-pressed', valor === filtro ? 'true' : 'false');
            b.addEventListener('click', () => { filtro = valor; pintarFiltros(); pintar(); });
            caja.appendChild(b);
        }
    }

    const lista = {
        async cargar() {
            const [todos, telegram] = await Promise.all([window.Ui.cargarTodo('/api/envios'),
                window.Api.pedir('/api/envios/telegram').catch(() => [])]);
            envios = todos;
            avisosTelegram = new Map(telegram.map((a) => [a.idEnvio, a]));
            barra.opciones('destino', window.Ui.opcionesUnicas(destinos, (d) => d.idDestinoVenta, (d) => d.nombreDestino));
            barra.opciones('comprador', window.Ui.opcionesUnicas(compradores, (c) => c.idComprador,
                (c) => c.nombreComprador));
            barra.opciones('vehiculo', window.Ui.opcionesUnicas(vehiculos, (v) => v.idVehiculo, (v) => v.placaVehiculo));
            pintar();
        }
    };

    async function cargar() {
        window.Ui.errorDePagina('');
        try {
            [pedidos, compradores, destinos, vehiculos, transportistas] = await Promise.all([
                window.Ui.cargarTodo('/api/pedidos'), window.Api.pedir('/api/compradores'),
                window.Api.pedir('/api/destinos'), window.Api.pedir('/api/vehiculos'),
                window.Api.pedir('/api/transportistas').catch(() => [])]);
            await lista.cargar();
            revisarSiHayClima();
        } catch (error) {
            window.Ui.errorDePagina(error.message);
        }
    }

    pintarFiltros();
    $('accion-principal').classList.remove('oculto');
    $('accion-principal').addEventListener('click', () => despachar().catch((e) => window.Ui.aviso(e.message, 'error')));
    window.Ui.alReintentar(cargar);
    cargar();
})();
