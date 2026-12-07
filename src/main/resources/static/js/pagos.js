'use strict';

(function () {
    if (!window.Estructura.montar({activo: 'pagos', titulo: () => 'Pagos'})) {
        return;
    }

    const $ = (id) => document.getElementById(id);
    const el = window.Ui.el;
    const ESTADOS_PAGO = {APROBADO: ['Aprobado', ''], PENDIENTE: ['Pendiente', 'espera'], RECHAZADO: ['Rechazado', 'error']};
    const ESTADOS_COMPROBANTE = {
        PENDIENTE: ['Pendiente: se está enviando a SUNAT', 'espera'], ACEPTADO: ['Aceptado por SUNAT', ''],
        OBSERVADO: ['Emitido con observaciones', 'espera'], RECHAZADO: ['No se pudo emitir', 'error'],
        SIMULADO: ['Simulado: sin validez tributaria', 'neutro']
    };

    let pedidos = [];
    let compradores = [];

    const pedidoDe = (id) => pedidos.find((p) => p.idPedido === id);
    const compradorDelPedido = (idPedido) => {
        const p = pedidoDe(idPedido);
        return p && compradores.find((x) => x.idComprador === p.idComprador);
    };
    const compradorDe = (idPedido) => (compradorDelPedido(idPedido) || {}).nombreComprador || '—';

    function medioDePago(p) {
        if (!p.marcaTarjeta) {
            return '—';
        }
        return p.marcaTarjeta + (p.ultimosCuatro ? ' ····' + p.ultimosCuatro : '');
    }

    function enlaceHttps(texto, url) {
        if (!url || !/^https:\/\//.test(url)) {
            return null;
        }
        const a = el('a', null, texto);
        a.href = url;
        a.target = '_blank';
        a.rel = 'noopener noreferrer';
        return a;
    }

    /** El PDF lo arma AgroRuta (el del proveedor suma el IGV a una línea exonerada). */
    function descargarPdf(idPago, boton) {
        return descargar('/api/pagos/' + idPago + '/comprobante.pdf', boton);
    }

    async function descargar(ruta, boton) {
        boton.disabled = true;
        try {
            const token = sessionStorage.getItem('agroruta.token');
            const respuesta = await fetch(ruta,
                {headers: {'Authorization': 'Bearer ' + token}, cache: 'no-store'});
            if (!respuesta.ok) {
                const datos = await respuesta.json().catch(() => null);
                throw new Error((datos && datos.error) || 'No se pudo generar el PDF. Inténtalo de nuevo.');
            }
            guardar(await respuesta.blob(), respuesta.headers.get('Content-Disposition'), 'comprobante.pdf');
        } catch (error) {
            window.Ui.aviso(error.message, 'error');
        } finally {
            boton.disabled = false;
        }
    }

    function guardar(contenido, disposicion, nombrePorDefecto) {
        const nombre = /filename="?([^";]+)"?/.exec(disposicion || '');
        const enlace = document.createElement('a');
        const url = URL.createObjectURL(contenido);
        enlace.href = url;
        enlace.download = nombre ? nombre[1] : nombrePorDefecto;
        document.body.appendChild(enlace);
        enlace.click();
        enlace.remove();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
    }

    async function verComprobante(pago) {
        const contenedor = el('div');
        const contenido = el('div', 'bloque');
        const parteBoleta = el('div', 'bloque');
        contenido.appendChild(el('p', 'suave', 'Cargando…'));
        contenedor.append(contenido, parteBoleta);
        pintarBoletaSunat(pago, parteBoleta);
        const cerrado = window.Ui.detalle({titulo: 'Comprobante del pago ' + pago.idPago, contenido: contenedor});

        async function pintar(comprobante) {
            const [estado, tono] = ESTADOS_COMPROBANTE[comprobante.estadoComprobante]
                || [comprobante.estadoComprobante, 'neutro'];
            contenido.replaceChildren(el('h3', null, 'Comprobante del sistema'));
            const cifras = el('div', 'cifras-liquidacion');
            const tipo = el('div', 'tarjeta');
            tipo.append(el('div', 'tarjeta__titulo', comprobante.tipoComprobante === 'FACTURA' ? 'Factura' : 'Boleta'),
                el('div', 'cifra', comprobante.numero));
            const situacion = el('div', 'tarjeta');
            situacion.append(el('div', 'tarjeta__titulo', 'Estado'), window.Ui.etiqueta(estado, tono));
            cifras.append(tipo, situacion);
            contenido.appendChild(cifras);
            if (comprobante.mensajeSunat) {
                contenido.appendChild(el('p', 'suave', comprobante.mensajeSunat));
            }
            const enlaces = el('p');
            if (['ACEPTADO', 'OBSERVADO', 'SIMULADO'].includes(comprobante.estadoComprobante)) {
                const pdf = window.Ui.boton('Descargar PDF', 'boton-secundario', () => descargarPdf(pago.idPago, pdf));
                enlaces.append(pdf, document.createTextNode('   '));
            }
            const xml = enlaceHttps('Ver XML enviado a SUNAT', comprobante.enlaceXml);
            if (xml) {
                enlaces.append(xml);
            }
            contenido.appendChild(enlaces);
            if (comprobante.estadoComprobante === 'PENDIENTE') {
                contenido.appendChild(el('p', 'suave', 'Intentos: ' + comprobante.intentos
                    + '. Se vuelve a intentar solo cada 5 minutos; también puedes hacerlo ahora.'));
                const fila = el('div', 'fila-acciones');
                fila.append(
                    window.Ui.boton('Reintentar el envío', '', () => accionar('reintentar', comprobante.idComprobante)),
                    window.Ui.boton('Consultar el estado', 'boton-secundario',
                        () => accionar('consultar', comprobante.idComprobante)));
                contenido.appendChild(fila);
            }
        }

        async function accionar(accion, id) {
            try {
                await pintar(await window.Api.pedir('/api/comprobantes/' + id + '/' + accion, {metodo: 'POST'}));
            } catch (error) {
                window.Ui.aviso(error.message, 'error');
            }
        }

        try {
            await pintar(await window.Api.pedir('/api/pagos/' + pago.idPago + '/comprobante'));
        } catch (error) {
            contenido.replaceChildren(el('p', error.estado === 404 ? 'suave' : 'aviso aviso--error',
                error.estado === 404 ? 'Este pago todavía no tiene comprobante.' : error.message));
        }
        await cerrado;
    }

    /** Fecha de hoy en Lima, como la pide un campo de fecha (AAAA-MM-DD). */
    const hoyEnLima = () => new Date().toLocaleDateString('en-CA', {timeZone: 'America/Lima'});

    function leerBase64(archivo) {
        return new Promise((resolver, rechazar) => {
            const lector = new FileReader();
            lector.onload = () => resolver(String(lector.result).split(',')[1] || '');
            lector.onerror = () => rechazar(new Error('No se pudo leer el archivo. Vuelve a elegirlo.'));
            lector.readAsDataURL(archivo);
        });
    }

    function campo(etiqueta, entrada) {
        const caja = el('div', 'campo');
        const rotulo = el('label', 'campo__etiqueta', etiqueta);
        rotulo.htmlFor = entrada.id;
        caja.append(rotulo, entrada);
        return caja;
    }

    function entradaDe(id, tipo, marcador) {
        const entrada = el('input', 'campo__entrada');
        entrada.id = id;
        entrada.type = tipo;
        entrada.autocomplete = 'off';
        if (marcador) {
            entrada.placeholder = marcador;
        }
        return entrada;
    }

    /**
     * Boleta emitida a mano en SUNAT (SOL o la app Emprender). Convive con el comprobante del sistema: este puede ser
     * simulado, y la boleta de SUNAT es la que vale ante SUNAT.
     */
    function pintarBoletaSunat(pago, contenedor) {
        contenedor.replaceChildren(el('h3', null, 'Boleta de SUNAT'));
        const boleta = boletasPorPago.get(pago.idPago);
        if (boleta) {
            const datos = el('dl', 'datos');
            datos.append(el('dt', null, 'Número'), el('dd', null, boleta.numero),
                el('dt', null, 'Emitida el'), el('dd', null, window.Ui.dia(boleta.fechaEmision)),
                el('dt', null, 'Registrada por'), el('dd', null, boleta.usuarioRegistro));
            const pdf = window.Ui.boton('Descargar boleta de SUNAT', 'boton-secundario',
                () => descargar('/api/pagos/' + pago.idPago + '/boleta-sunat.pdf', pdf));
            contenedor.append(datos, pdf);
            return;
        }
        contenedor.appendChild(el('p', 'suave', 'Emite la boleta en SUNAT (SOL o la app Emprender) por '
            + window.Ui.dinero(pago.monto) + ' y regístrala aquí con el PDF que te da SUNAT. '
            + 'El comprador podrá descargarla desde su página de pago.'));
        const serie = entradaDe('boleta-serie', 'text', 'EB01');
        serie.maxLength = 4;
        const numero = entradaDe('boleta-numero', 'text', '15');
        numero.inputMode = 'numeric';
        const fecha = entradaDe('boleta-fecha', 'date');
        fecha.value = hoyEnLima();
        fecha.max = hoyEnLima();
        const archivo = entradaDe('boleta-pdf', 'file');
        archivo.accept = 'application/pdf,.pdf';
        const nota = el('p', 'suave');
        nota.setAttribute('aria-live', 'polite');
        const registrar = window.Ui.boton('Registrar boleta', '', async () => {
            const elegido = archivo.files && archivo.files[0];
            if (!/^[A-Za-z0-9]{4}$/.test(serie.value.trim())) {
                nota.textContent = 'La serie tiene 4 letras o números, como EB01.';
                serie.focus();
                return;
            }
            if (!/^\d{1,8}$/.test(numero.value.trim())) {
                nota.textContent = 'Escribe el número de la boleta, solo con cifras.';
                numero.focus();
                return;
            }
            if (!fecha.value) {
                nota.textContent = 'Elige la fecha en que emitiste la boleta.';
                fecha.focus();
                return;
            }
            if (!elegido) {
                nota.textContent = 'Adjunta el PDF de la boleta que te dio SUNAT.';
                archivo.focus();
                return;
            }
            if (elegido.size > 2 * 1024 * 1024) {
                nota.textContent = 'El PDF pesa más de 2 MB.';
                return;
            }
            registrar.disabled = true;
            nota.textContent = 'Guardando…';
            try {
                const guardada = await window.Api.pedir('/api/pagos/' + pago.idPago + '/boleta-sunat', {
                    metodo: 'POST',
                    cuerpo: {serie: serie.value.trim().toUpperCase(), numero: Number(numero.value.trim()),
                        fechaEmision: fecha.value, pdfBase64: await leerBase64(elegido)}
                });
                boletasPorPago.set(pago.idPago, guardada);
                window.Ui.aviso('Boleta ' + guardada.numero + ' registrada');
                pintarBoletaSunat(pago, contenedor);
                pintarPagos();
            } catch (error) {
                nota.textContent = error.message;
                registrar.disabled = false;
            }
        });
        contenedor.append(campo('Serie', serie), campo('Número', numero), campo('Fecha de emisión', fecha),
            campo('PDF de la boleta', archivo), registrar, nota);
    }

    /** El último correo con el que pagó ese comprador, para no escribirlo de nuevo. */
    function correoConocido(idPedido) {
        const comprador = compradorDelPedido(idPedido);
        if (!comprador) {
            return '';
        }
        const suyo = pagos.filter((p) => (pedidoDe(p.idPedido) || {}).idComprador === comprador.idComprador
            && p.emailPagador).sort((a, b) => b.idPago - a.idPago)[0];
        return suyo ? suyo.emailPagador : '';
    }

    /** Casilla para mandar el enlace al correo del comprador (Gmail u otro). */
    function formularioCorreo(liquidacion, alCambiarEnlace) {
        const caja = el('div', 'bloque');
        const etiqueta = el('label', 'campo__etiqueta', 'Enviar el enlace al correo del comprador');
        etiqueta.htmlFor = 'correo-comprador';
        const fila = el('div', 'enlace-copiable');
        const entrada = el('input', 'campo__entrada');
        entrada.id = 'correo-comprador';
        entrada.type = 'email';
        entrada.autocomplete = 'off';
        entrada.placeholder = 'comprador@gmail.com';
        entrada.value = correoConocido(liquidacion.idPedido);
        const enviar = window.Ui.boton('Enviar al correo', '');
        fila.append(entrada, enviar);
        const nota = el('p', 'suave');
        nota.setAttribute('aria-live', 'polite');
        caja.append(etiqueta, fila, nota);
        async function mandar() {
            const correo = entrada.value.trim();
            if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(correo)) {
                nota.textContent = 'Escribe un correo válido, por ejemplo comprador@gmail.com.';
                entrada.focus();
                return;
            }
            enviar.disabled = true;
            nota.textContent = 'Enviando…';
            try {
                const r = await window.Api.pedir('/api/envios/' + liquidacion.idEnvio + '/enlace-pago/correo',
                    {metodo: 'POST', cuerpo: {correo}});
                alCambiarEnlace(r.urlPago, r.fechaExpiracion);
                nota.textContent = 'Listo: el correo sale en un minuto hacia ' + r.correo
                    + '. Abajo tienes el mismo enlace que recibirá el comprador.';
                window.Ui.aviso('Enlace enviado a ' + r.correo);
            } catch (error) {
                nota.textContent = error.message;
            } finally {
                enviar.disabled = false;
            }
        }
        enviar.addEventListener('click', mandar);
        entrada.addEventListener('keydown', (evento) => {
            if (evento.key === 'Enter') {
                evento.preventDefault();
                mandar();
            }
        });
        return caja;
    }

    // Abrir esta ventana no genera nada: el enlace del comprador solo se renueva al enviarlo o al pedirlo, y nunca se
    // toca el del conductor.
    async function enlaceDePago(liquidacion) {
        const contenido = el('div');
        const resultado = el('div', 'bloque');
        const mostrar = (url, vence) => {
            const abrir = el('a', 'boton', 'Abrir la página de pago');
            abrir.href = url;
            abrir.target = '_blank';
            abrir.rel = 'noopener';
            const botones = el('div', 'fila-acciones bloque');
            botones.appendChild(abrir);
            resultado.replaceChildren(botones, window.Ui.campoCopiable('Enlace de pago', url),
                el('p', 'suave', 'Vence el ' + window.Ui.fecha(vence)));
        };
        const generar = window.Ui.boton('Solo generar el enlace para copiarlo', 'boton-secundario', async () => {
            generar.disabled = true;
            try {
                const r = await window.Api.pedir('/api/envios/' + liquidacion.idEnvio + '/enlaces?tipo=COMPRADOR',
                    {metodo: 'POST'});
                mostrar(window.location.origin + '/pago.html#t=' + r.tokenComprador, r.fechaExpiracion);
            } catch (error) {
                window.Ui.aviso(error.message, 'error');
            } finally {
                generar.disabled = false;
            }
        });
        contenido.append(
            el('p', 'suave', 'Con el enlace el comprador paga con tarjeta, PayPal o PagoEfectivo, sin contraseña. '
                + 'Cada enlace nuevo reemplaza al anterior del comprador.'),
            formularioCorreo(liquidacion, mostrar), generar, resultado);
        await window.Ui.detalle({titulo: 'Cobrar el pedido ' + liquidacion.idPedido, contenido, ancho: true});
    }

    function pintarPorCobrar(liquidaciones, pagos) {
        const aprobadas = new Set(pagos.filter((p) => p.estadoPago === 'APROBADO').map((p) => p.idLiquidacion));
        // Una entrega sin importe (todo fue merma o rechazo) no tiene nada que cobrar.
        const pendientes = liquidaciones.filter((l) => !aprobadas.has(l.idLiquidacion) && Number(l.ingresoReal) > 0);
        const ultimoDe = (l) => pagos.find((p) => p.idLiquidacion === l.idLiquidacion);
        window.Ui.tabla($('por-cobrar'), [
            {titulo: 'Pedido', clase: 'largo', valor: (l) => l.idPedido},
            {titulo: 'Comprador', clase: 'largo', valor: (l) => compradorDe(l.idPedido)},
            {titulo: 'Entregado', valor: (l) => window.Ui.fecha(l.fechaEntrega)},
            {titulo: 'Importe a cobrar', valor: (l) => window.Ui.dinero(l.ingresoReal)},
            {titulo: 'Situación', valor: (l) => {
                const u = ultimoDe(l);
                return u ? window.Ui.etiqueta(ESTADOS_PAGO[u.estadoPago][0], ESTADOS_PAGO[u.estadoPago][1])
                    : window.Ui.etiqueta('Sin pagar', 'espera');
            }}
        ], pendientes, {
            vacio: {titulo: 'No hay nada por cobrar', texto: 'Todo lo entregado ya está pagado.'},
            acciones: (l) => [window.Ui.boton('Enlace de pago', '', () => enlaceDePago(l))]
        });
    }

    let pagos = [];
    let boletasPorPago = new Map();
    const MEDIOS = {visa: 'Visa', mastercard: 'Mastercard', amex: 'American Express', diners: 'Diners',
        paypal: 'PayPal', pagoefectivo: 'PagoEfectivo'};
    const filtros = window.Ui.barraFiltros($('barra-filtros'), [
        {id: 'texto', tipo: 'busqueda', etiqueta: 'Buscar', marcador: 'N.º, pedido, comprador o correo…'},
        {id: 'estado', tipo: 'select', etiqueta: 'Estado',
            opciones: Object.entries(ESTADOS_PAGO).map(([valor, [texto]]) => [valor, texto])},
        {id: 'medio', tipo: 'select', etiqueta: 'Medio de pago'},
        {id: 'comprador', tipo: 'select', etiqueta: 'Comprador'},
        {id: 'desde', tipo: 'fecha', etiqueta: 'Desde'},
        {id: 'hasta', tipo: 'fecha', etiqueta: 'Hasta'}
    ], pintarPagos);

    const medioClave = (p) => (p.marcaTarjeta || '').toLowerCase();
    const idCompradorDe = (p) => (pedidoDe(p.idPedido) || {}).idComprador;

    function pintarPagos() {
        const f = filtros.valores();
        const visibles = pagos.filter((p) => window.Ui.coincide(f.texto, p.idPago, p.idPedido,
            compradorDe(p.idPedido), p.emailPagador)
            && (!f.estado || p.estadoPago === f.estado)
            && (!f.medio || medioClave(p) === f.medio)
            && (!f.comprador || String(idCompradorDe(p)) === f.comprador)
            && window.Ui.entreFechas(p.fechaActualizacion, f.desde, f.hasta));
        filtros.contar(visibles.length, pagos.length);
        const filtrando = Object.values(f).some(Boolean);
        window.Ui.tabla($('lista'), [
            {titulo: 'N.º', valor: (p) => p.idPago},
            {titulo: 'Pedido', valor: (p) => p.idPedido},
            {titulo: 'Comprador', clase: 'largo', valor: (p) => compradorDe(p.idPedido)},
            {titulo: 'Monto', clase: 'numero', valor: (p) => window.Ui.dinero(p.monto)},
            {titulo: 'Estado', valor: (p) => window.Ui.etiqueta((ESTADOS_PAGO[p.estadoPago] || [p.estadoPago])[0],
                (ESTADOS_PAGO[p.estadoPago] || [])[1])},
            {titulo: 'Medio de pago', valor: medioDePago},
            {titulo: 'Correo', clase: 'largo', valor: (p) => p.emailPagador},
            {titulo: 'Fecha', valor: (p) => window.Ui.fecha(p.fechaActualizacion)},
            {titulo: 'Boleta SUNAT', valor: (p) => {
                if (p.estadoPago !== 'APROBADO') {
                    return '—';
                }
                const boleta = boletasPorPago.get(p.idPago);
                return boleta ? boleta.numero : window.Ui.etiqueta('Falta', 'espera');
            }}
        ], visibles, {
            vacio: filtrando ? {titulo: 'Ningún pago coincide', texto: 'Cambia la búsqueda o pulsa «Limpiar».'}
                : {titulo: 'Aún no hay pagos', texto: 'Cuando un comprador pague con su enlace, aparecerá aquí.'},
            acciones: (p) => p.estadoPago === 'APROBADO'
                ? [window.Ui.boton('Ver comprobante', 'boton-secundario', () => verComprobante(p))] : []
        });
    }

    async function cargar() {
        window.Ui.errorDePagina('');
        try {
            let liquidaciones;
            let todosLosPagos;
            let boletas;
            [pedidos, compradores, liquidaciones, todosLosPagos, boletas] = await Promise.all([
                window.Ui.cargarTodo('/api/pedidos'), window.Api.pedir('/api/compradores'),
                window.Ui.cargarTodo('/api/liquidaciones'), window.Ui.cargarTodo('/api/pagos'),
                window.Api.pedir('/api/pagos/boletas-sunat')]);
            boletasPorPago = new Map(boletas.map((b) => [b.idPago, b]));
            pintarPorCobrar(liquidaciones, todosLosPagos);
            pagos = todosLosPagos;
            filtros.opciones('medio', window.Ui.opcionesUnicas(pagos, medioClave,
                (p) => MEDIOS[medioClave(p)] || p.marcaTarjeta));
            filtros.opciones('comprador', window.Ui.opcionesUnicas(compradores, (c) => c.idComprador,
                (c) => c.nombreComprador));
            pintarPagos();
        } catch (error) {
            window.Ui.errorDePagina(error.message);
        }
    }

    window.Ui.alReintentar(cargar);
    cargar();
})();
