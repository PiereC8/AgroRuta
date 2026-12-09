// RFF-04: pantalla Transporte (transportistas y vehículos).
// Integración (2): SOAT de cada vehículo y licencia de cada conductor, con la fecha de la última revisión.
'use strict';

(function () {
    if (!window.Estructura.montar({activo: 'transporte', titulo: () => 'Transporte'})) {
        return;
    }

    const $ = (id) => document.getElementById(id);
    const puedeEscribir = window.Ui.puedeEscribir();
    const vistaTransportistas = window.Ui.el('div');
    const vistaVehiculos = window.Ui.el('div');
    let transportistas = [];
    let vehiculos = [];
    // Conductores que ya conectaron su Telegram: a ellos el bot les manda cada viaje.
    let conTelegram = new Set();
    let pestanaActual = 0;

    // Texto y color de cada situación; el texto siempre acompaña al color.
    const SITUACIONES = {VIGENTE: ['Vigente', ''], POR_VENCER: ['Por vencer', 'espera'], VENCIDO: ['Vencido', 'error'],
        NO_ENCONTRADO: ['No aparece', 'neutro']};
    const FILTRO_VIGENCIA = [['VENCIDO', 'Vencido'], ['POR_VENCER', 'Por vencer'], ['VIGENTE', 'Vigente'],
        ['NO_ENCONTRADO', 'No aparece'], ['SIN_REVISAR', 'Sin revisar']];
    const situacionDe = (v) => (v ? v.situacion : 'SIN_REVISAR');

    /** Etiqueta con la situación y, debajo, de cuándo es el dato (para saber si es viejo). */
    function celdaVigencia(v, sinDato) {
        const celda = window.Ui.el('span', 'vigencia');
        if (!v) {
            celda.append(window.Ui.etiqueta(sinDato || 'Sin revisar', 'neutro'));
            return celda;
        }
        const [texto, tono] = SITUACIONES[v.situacion] || [v.situacion, 'neutro'];
        const etiqueta = window.Ui.etiqueta(texto, tono);
        etiqueta.title = v.mensaje;
        const fecha = window.Ui.el('small', 'vigencia__fecha', (v.vence ? 'Vence ' + window.Ui.dia(v.vence) : 'Sin fecha')
            + (v.simulado ? ' · prueba' : ''));
        fecha.title = 'Revisado el ' + window.Ui.fecha(v.revisadoEn) + (v.simulado ? ' (dato de prueba)' : '');
        celda.append(etiqueta, fecha, window.Ui.el('small', 'vigencia__fecha', 'Revisado ' + haceCuanto(v.revisadoEn)));
        return celda;
    }

    /** «hoy», «ayer» o «hace N días»: basta para saber si el dato es viejo. */
    function haceCuanto(instante) {
        const dias = Math.floor((Date.now() - new Date(instante).getTime()) / 864e5);
        return dias <= 0 ? 'hoy' : dias === 1 ? 'ayer' : 'hace ' + dias + ' días';
    }

    // Tarjetas de resumen, como las del Inicio. Al pulsar una, se abre la pestaña con ese filtro puesto.
    function pintarResumen() {
        const cuenta = (lista, campo, situacion) => lista.filter((x) => situacionDe(x[campo]) === situacion).length;
        const conDni = transportistas.filter((t) => t.dniTransportista);
        const tarjetas = [
            {titulo: 'Licencias vencidas', cifra: cuenta(transportistas, 'licencia', 'VENCIDO'), tono: 'error',
                detalle: 'Sus vehículos no pueden salir.', pestana: 0, filtro: ['licencia', 'VENCIDO']},
            {titulo: 'SOAT vencidos', cifra: cuenta(vehiculos, 'soat', 'VENCIDO'), tono: 'error',
                detalle: 'No se pueden despachar.', pestana: 1, filtro: ['soat', 'VENCIDO']},
            {titulo: 'Por vencer en 15 días', tono: 'atencion',
                cifra: cuenta(vehiculos, 'soat', 'POR_VENCER') + cuenta(transportistas, 'licencia', 'POR_VENCER'),
                partes: [cuenta(vehiculos, 'soat', 'POR_VENCER'), cuenta(transportistas, 'licencia', 'POR_VENCER')],
                filtroSoat: 'POR_VENCER'},
            {titulo: 'Sin revisar', tono: 'neutro',
                cifra: cuenta(vehiculos, 'soat', 'SIN_REVISAR') + cuenta(conDni, 'licencia', 'SIN_REVISAR'),
                partes: [cuenta(vehiculos, 'soat', 'SIN_REVISAR'), cuenta(conDni, 'licencia', 'SIN_REVISAR')],
                filtroSoat: 'SIN_REVISAR'}
        ];
        $('resumen').replaceChildren(...tarjetas.map((t) => {
            if (t.partes) {
                // Si hay SOAT en esa situación se abre Vehículos; si no, Transportistas.
                t.detalle = t.partes[0] + ' SOAT · ' + t.partes[1] + (t.partes[1] === 1 ? ' licencia' : ' licencias');
                [t.pestana, t.filtro] = t.partes[0] > 0 || t.partes[1] === 0 ? [1, ['soat', t.filtroSoat]]
                    : [0, ['licencia', t.filtroSoat]];
            }
            const caja = window.Ui.el('button', 'tarjeta tarjeta-resumen'
                + (t.cifra > 0 ? ' tarjeta-resumen--' + t.tono : ''));
            caja.type = 'button';
            caja.setAttribute('aria-label', t.titulo + ': ' + t.cifra + '. ' + t.detalle + ' Ver en la lista.');
            caja.append(window.Ui.el('span', 'tarjeta__titulo', t.titulo), window.Ui.el('span', 'cifra', String(t.cifra)),
                window.Ui.el('span', 'suave', t.cifra > 0 ? t.detalle : 'Nada pendiente.'));
            caja.addEventListener('click', () => {
                pestanasTransporte.activar(t.pestana, false);
                (t.pestana === 0 ? filtrosTransportistas : filtrosVehiculos).fijar(t.filtro[0], t.filtro[1]);
                $('pestanas').scrollIntoView({behavior: 'smooth', block: 'start'});
            });
            return caja;
        }));
    }

    // El SOAT tarda unos 20 s en json.pe: mientras tanto el botón dice que está consultando y no se puede repetir.
    async function revisar(ruta, nombre, boton) {
        const texto = boton ? boton.textContent : '';
        if (boton) {
            boton.disabled = true;
            boton.textContent = 'Consultando…';
        }
        try {
            const v = await window.Api.pedir(ruta, {metodo: 'POST'});
            window.Ui.aviso(v.mensaje + (v.simulado ? ' (dato de prueba)' : ''),
                v.situacion === 'VENCIDO' ? 'error' : undefined);
            cargar();
        } catch (error) {
            window.Ui.aviso('No se pudo revisar ' + nombre + ': ' + error.message
                + ' Se mantiene lo último guardado.', 'error');
        } finally {
            if (boton) {
                boton.disabled = false;
                boton.textContent = texto;
            }
        }
    }

    // RFF-23: cada pestaña tiene su barra de búsqueda y filtros, y su tabla debajo.
    const barraTransportistas = window.Ui.el('div');
    const listaTransportistas = window.Ui.el('div');
    const barraVehiculos = window.Ui.el('div');
    const listaVehiculos = window.Ui.el('div');
    vistaTransportistas.append(barraTransportistas, listaTransportistas);
    vistaVehiculos.append(barraVehiculos, listaVehiculos);

    const filtrosTransportistas = window.Ui.barraFiltros(barraTransportistas, [
        {id: 'texto', tipo: 'busqueda', etiqueta: 'Buscar', marcador: 'Nombre o teléfono…'},
        // Sin teléfono no se le puede mandar el enlace por WhatsApp al despachar.
        {id: 'telefono', tipo: 'select', etiqueta: 'Teléfono', opciones: [['SI', 'Con teléfono'], ['NO', 'Sin teléfono']]},
        {id: 'vehiculos', tipo: 'select', etiqueta: 'Vehículos', opciones: [['SI', 'Con vehículos'], ['NO', 'Sin vehículos']]},
        {id: 'licencia', tipo: 'select', etiqueta: 'Licencia', opciones: FILTRO_VIGENCIA}
    ], pintarTransportistas);

    const filtrosVehiculos = window.Ui.barraFiltros(barraVehiculos, [
        {id: 'texto', tipo: 'busqueda', etiqueta: 'Buscar', marcador: 'Placa o transportista…'},
        {id: 'transportista', tipo: 'select', etiqueta: 'Transportista'},
        // Para despachar un pedido grande hace falta un vehículo que lo cargue.
        {id: 'capacidad', tipo: 'select', etiqueta: 'Carga al menos',
            opciones: [['1000', '1,000 kg'], ['5000', '5,000 kg'], ['10000', '10,000 kg'], ['20000', '20,000 kg']]},
        {id: 'soat', tipo: 'select', etiqueta: 'SOAT', opciones: FILTRO_VIGENCIA}
    ], pintarVehiculos);

    const vehiculosDe = (idTransportista) => vehiculos.filter((v) => v.idTransportista === idTransportista).length;

    function pintarTransportistas() {
        const f = filtrosTransportistas.valores();
        const visibles = transportistas.filter((t) => window.Ui.coincide(f.texto, t.nombreTransportista,
                t.telefonoTransportista)
            && (!f.telefono || (f.telefono === 'SI') === Boolean(t.telefonoTransportista))
            && (!f.vehiculos || (f.vehiculos === 'SI') === (vehiculosDe(t.idTransportista) > 0))
            && (!f.licencia || situacionDe(t.licencia) === f.licencia));
        filtrosTransportistas.contar(visibles.length, transportistas.length);
        const filtrando = Object.values(f).some(Boolean);
        window.Ui.tabla(listaTransportistas, [
            {titulo: 'Nombre', clase: 'largo', valor: (t) => t.nombreTransportista},
            {titulo: 'Teléfono', valor: (t) => t.telefonoTransportista},
            {titulo: 'DNI', valor: (t) => t.dniTransportista
                ? t.dniTransportista + (t.verificado ? ' ✓ verificado' : '') : '—'},
            {titulo: 'Vehículos', valor: (t) => vehiculosDe(t.idTransportista)},
            {titulo: 'Licencia', valor: (t) => celdaVigencia(t.licencia, t.dniTransportista ? 'Sin revisar' : 'Falta DNI')},
            {titulo: 'Telegram', valor: (t) => conTelegram.has(t.idTransportista)
                ? window.Ui.etiqueta('Conectado', '') : window.Ui.etiqueta('No conectado', 'neutro')}
        ], visibles, {
            acciones: puedeEscribir
                ? (t) => [window.Ui.boton('Editar', 'boton-secundario', () => registrarTransportista(t)),
                    window.Ui.boton('Constancias', 'boton-secundario', () => verConstancias(t)),
                    conTelegram.has(t.idTransportista)
                        ? window.Ui.boton('Desconectar Telegram', 'boton-secundario', () => desconectarTelegram(t))
                        : window.Ui.boton('Conectar Telegram', 'boton-secundario',
                            (e) => conectarTelegram(t, e.currentTarget)),
                    ...(t.dniTransportista ? [window.Ui.boton('Revisar licencia', 'boton-secundario',
                        (e) => revisar('/api/transportistas/' + t.idTransportista + '/revision', 'la licencia',
                            e.currentTarget))] : [])]
                : undefined,
            vacio: filtrando
                ? {titulo: 'Ningún transportista coincide', texto: 'Cambia la búsqueda o pulsa «Limpiar».'}
                : {titulo: 'Aún no hay transportistas',
                    texto: puedeEscribir ? 'Registra al primero para poder asignarle vehículos.'
                        : 'El Dueño del negocio los registra.'}
        });
    }

    function pintarVehiculos() {
        const f = filtrosVehiculos.valores();
        const visibles = vehiculos.filter((v) => window.Ui.coincide(f.texto, v.placaVehiculo, nombreDe(v.idTransportista))
            && (!f.transportista || String(v.idTransportista) === f.transportista)
            && (!f.capacidad || Number(v.capacidadKg) >= Number(f.capacidad))
            && (!f.soat || situacionDe(v.soat) === f.soat));
        filtrosVehiculos.contar(visibles.length, vehiculos.length);
        const filtrando = Object.values(f).some(Boolean);
        window.Ui.tabla(listaVehiculos, [
            {titulo: 'Placa', valor: (v) => v.placaVehiculo},
            {titulo: 'Transportista', clase: 'largo', valor: (v) => nombreDe(v.idTransportista)},
            {titulo: 'Capacidad', valor: (v) => window.Ui.kilos(v.capacidadKg)},
            {titulo: 'SOAT', valor: (v) => celdaVigencia(v.soat)}
        ], visibles, {
            acciones: puedeEscribir
                ? (v) => [window.Ui.boton('Revisar SOAT', 'boton-secundario',
                    (e) => revisar('/api/vehiculos/' + v.idVehiculo + '/revision', 'el SOAT', e.currentTarget))]
                : undefined,
            vacio: filtrando
                ? {titulo: 'Ningún vehículo coincide', texto: 'Cambia la búsqueda o pulsa «Limpiar».'}
                : {titulo: 'Aún no hay vehículos',
                    texto: puedeEscribir ? 'Registra un vehículo para poder despachar pedidos.'
                        : 'El Dueño del negocio los registra.'}
        });
    }

    function telefonoValido(valor) {
        return !valor || /^[0-9+() -]{6,20}$/.test(valor) ? null : 'Escribe solo números, por ejemplo 987654321.';
    }

    function nombreDe(idTransportista) {
        const t = transportistas.find((x) => x.idTransportista === idTransportista);
        return t ? t.nombreTransportista : '—';
    }

    function dniValido(valor) {
        return !valor || /^\d{8}$/.test(valor) ? null : 'El DNI tiene 8 dígitos.';
    }

    const MEDIOS = {PRESENCIAL: 'En persona', MENSAJE: 'Por mensaje (WhatsApp, correo…)'};
    // Ley 29733: el mismo texto que ConstanciaConductor.TEXTO_VIGENTE (versión 1). Se le lee al conductor.
    const TEXTO_AUTORIZACION = 'Autorizo a este negocio a consultar mi DNI en RENIEC, a través del servicio de '
        + 'consulta que usa AgroRuta, solo para comprobar mi identidad como conductor de sus envíos. No se usará para '
        + 'otra cosa. Puedo retirar esta autorización cuando quiera (Ley 29733, de protección de datos personales).';

    // Pregunta a RENIEC y llena el nombre. Nada se guarda todavía; al guardar, el servidor vuelve a comprobar.
    async function buscarDni(dni, entradas) {
        const mal = dni ? dniValido(dni) : 'Escribe primero el DNI.';
        if (mal) {
            return mal;
        }
        if (!entradas.get('autorizado').entrada.checked) {
            return 'Marca primero que el conductor autorizó consultar su DNI.';
        }
        const nombreEscrito = entradas.get('nombreTransportista').entrada.value.trim();
        const r = await window.Api.pedir('/api/transportistas/consultar-dni', {metodo: 'POST',
            cuerpo: {dni, autorizado: true, nombreEscrito}});
        if (r.estado === 'DESACTIVADO') {
            return 'La consulta a RENIEC no está conectada: se guardará sin verificar.';
        }
        if (r.estado === 'NO_DISPONIBLE') {
            return 'Ahora no se puede consultar a RENIEC. Se guardará sin verificar.';
        }
        if (r.estado === 'NO_ENCONTRADO') {
            return 'RENIEC no tiene registrado ese DNI. Revisa que esté bien escrito.';
        }
        const nombre = entradas.get('nombreTransportista').entrada;
        nombre.value = r.nombre;
        nombre.dispatchEvent(new Event('input'));
        const lineas = [(r.simulado ? 'Dato SIMULADO, no es de RENIEC: ' : 'Datos de RENIEC: ') + r.nombre + '.'];
        if (r.nombreCoincide === true) {
            lineas.push('✓ Coincide con el nombre que escribiste.');
        } else if (r.nombreCoincide === false) {
            lineas.push('⚠ No coincide con «' + nombreEscrito + '». Revisa que sea la misma persona: se guardará '
                + 'el nombre oficial.');
        }
        return lineas.join('\n');
    }

    // Ley 29733: cuándo autorizó o retiró el permiso, quién lo registró, por qué medio y el texto exacto.
    async function verConstancias(t) {
        let constancias;
        try {
            constancias = await window.Api.pedir('/api/transportistas/' + t.idTransportista + '/constancias');
        } catch (error) {
            window.Ui.aviso(error.message, 'error');
            return;
        }
        const el = window.Ui.el;
        const caja = el('div');
        if (constancias.length === 0) {
            caja.append(el('p', null, 'No hay constancias: este conductor no ha autorizado que se consulte su DNI.'));
        }
        for (const k of constancias) {
            const bloque = el('section', 'constancia');
            bloque.append(el('h3', null, (k.accion === 'OTORGA' ? 'Autorizó' : 'Retiró la autorización') + ' — '
                    + window.Ui.fecha(k.registradaEn)),
                el('p', 'suave', 'Medio: ' + (MEDIOS[k.medio] || k.medio) + '. Registró: ' + k.registradaPor + '. '
                    + (k.documento ? 'DNI: ' + k.documento + '. ' : '') + 'Texto versión ' + k.versionTexto + '.'),
                el('blockquote', null, k.texto));
            caja.append(bloque);
        }
        await window.Ui.detalle({titulo: 'Constancias de ' + t.nombreTransportista, contenido: caja});
    }

    // Sin transportista: registrar uno nuevo. Con transportista: corregir su nombre, teléfono o DNI.
    async function registrarTransportista(actual) {
        const editar = Boolean(actual && actual.idTransportista);
        const t = editar ? actual : {};
        const creado = await window.Ui.panel({
            titulo: editar ? 'Editar transportista' : 'Registrar transportista',
            textoEnviar: editar ? 'Guardar cambios' : 'Registrar transportista',
            campos: [
                {id: 'nombreTransportista', etiqueta: 'Nombre', tipo: 'texto', requerido: true,
                    valor: t.nombreTransportista},
                {id: 'telefonoTransportista', etiqueta: 'Teléfono', tipo: 'telefono', validar: telefonoValido,
                    valor: t.telefonoTransportista,
                    ayuda: 'A este número se le manda por WhatsApp el enlace para compartir su ubicación.'},
                {id: 'dniTransportista', etiqueta: 'DNI del conductor', tipo: 'texto', validar: dniValido,
                    valor: t.dniTransportista, marcador: '12345678',
                    accion: {texto: 'Buscar en RENIEC', alPulsar: buscarDni},
                    ayuda: 'Sirve para comprobarlo en RENIEC y para revisar su licencia de conducir (consulta en '
                        + 'json.pe, no es la página del MTC). Si la licencia figura vencida, no se podrá despachar con '
                        + 'sus vehículos.'},
                {id: 'autorizado', etiqueta: 'El conductor autorizó consultar su DNI', tipo: 'casilla',
                    valor: t.autorizado,
                    ayuda: 'Léele este texto y marca solo si acepta: «' + TEXTO_AUTORIZACION + '» Sin marcarla, se '
                        + 'guarda sin verificar. Queda una constancia con la fecha, tu usuario y el medio.'},
                {id: 'medio', etiqueta: 'Cómo autorizó (o retiró) el permiso', tipo: 'select',
                    opciones: Object.entries(MEDIOS).map(([valor, texto]) => ({valor, texto})),
                    ayuda: 'Hace falta si marcas o desmarcas la casilla de arriba.'}
            ],
            enviar: async (v) => {
                const guardar = (sinVerificar) => window.Api.pedir('/api/transportistas'
                    + (editar ? '/' + t.idTransportista : ''), {
                    metodo: editar ? 'PUT' : 'POST',
                    cuerpo: {nombreTransportista: v.nombreTransportista,
                        telefonoTransportista: v.telefonoTransportista || null,
                        dniTransportista: v.dniTransportista || null,
                        autorizado: v.autorizado, medio: v.medio || null, sinVerificar}
                });
                try {
                    return await guardar(false);
                } catch (error) {
                    // 422: RENIEC no tiene ese DNI (puede estar mal escrito).
                    if (error.estado === 422 && window.confirm(error.message + '. ¿Guardarlo de todos modos?')) {
                        return guardar(true);
                    }
                    throw error;
                }
            }
        });
        if (creado) {
            window.Ui.aviso(editar ? 'Datos del transportista guardados' : 'Transportista registrado');
            cargar();
        }
    }

    async function registrarVehiculo() {
        if (transportistas.length === 0) {
            await window.Ui.detalle({
                titulo: 'Primero registra un transportista',
                texto: 'Cada vehículo pertenece a un transportista. Registra al transportista y vuelve aquí.',
                contenido: window.Ui.el('span')
            });
            return;
        }
        const creado = await window.Ui.panel({
            titulo: 'Registrar vehículo',
            textoEnviar: 'Registrar vehículo',
            campos: [
                {id: 'idTransportista', etiqueta: 'Transportista', tipo: 'select', requerido: true,
                    opciones: transportistas.map((t) => ({valor: t.idTransportista, texto: t.nombreTransportista}))},
                {id: 'placaVehiculo', etiqueta: 'Placa', tipo: 'texto', requerido: true, marcador: 'ABC-123',
                    validar: (v) => /^[A-Za-z0-9]{3}-?[A-Za-z0-9]{3,4}$/.test(v) ? null : 'La placa debe verse así: ABC-123.'},
                {id: 'capacidadKg', etiqueta: 'Capacidad en kilos', tipo: 'numero', requerido: true, maximo: 100000,
                    ayuda: 'Lo máximo que carga el vehículo.'}
            ],
            enviar: (v) => window.Api.pedir('/api/vehiculos', {
                metodo: 'POST',
                cuerpo: {idTransportista: Number(v.idTransportista), placaVehiculo: v.placaVehiculo,
                    capacidadKg: v.capacidadKg}
            })
        });
        if (creado) {
            window.Ui.aviso('Vehículo registrado');
            cargar();
        }
    }

    // Telegram: el conductor abre el enlace en su celular y pulsa «Iniciar». Desde ahí, cada despacho le llega solo.
    // El enlace sirve una sola vez y por 24 horas. Se le puede pasar por WhatsApp o que escanee el QR.
    async function conectarTelegram(t, boton) {
        boton.disabled = true;
        let enlace;
        try {
            enlace = await window.Api.pedir('/api/transportistas/' + t.idTransportista + '/telegram', {metodo: 'POST'});
        } catch (error) {
            window.Ui.aviso(error.message, 'error');
            return;
        } finally {
            boton.disabled = false;
        }
        const el = window.Ui.el;
        const contenido = el('div');
        contenido.appendChild(el('ol', null));
        for (const paso of ['Pásale este enlace a ' + t.nombreTransportista + ' (por WhatsApp o que escanee el código).',
            'Lo abre en su celular y pulsa «Iniciar» en Telegram.',
            'Listo: desde el próximo despacho, el bot le manda el viaje con el botón «Abrir mi viaje».']) {
            contenido.firstChild.appendChild(el('li', null, paso));
        }
        const numero = numeroWhatsapp(t.telefonoTransportista);
        if (numero) {
            const a = el('a', 'boton boton-ancho boton--grande', 'Enviar por WhatsApp a ' + t.nombreTransportista);
            a.href = 'https://wa.me/' + numero + '?text=' + encodeURIComponent('Hola ' + t.nombreTransportista
                + ', abre este enlace en tu celular y pulsa «Iniciar» para recibir tus viajes de AgroRuta por '
                + 'Telegram:\n' + enlace.url);
            a.target = '_blank';
            a.rel = 'noopener';
            contenido.appendChild(a);
        }
        contenido.append(window.Ui.codigoQr(enlace.url, 'Código para conectar Telegram'),
            window.Ui.campoCopiable('Enlace para conectar', enlace.url),
            el('p', 'suave', 'Sirve una sola vez. Vence el ' + window.Ui.fecha(enlace.fechaExpiracion)));
        await window.Ui.detalle({titulo: 'Conectar Telegram de ' + t.nombreTransportista, contenido});
        cargar();
    }

    async function desconectarTelegram(t) {
        const acepto = await window.Ui.confirmar({
            titulo: 'Desconectar Telegram de ' + t.nombreTransportista,
            texto: 'El bot dejará de mandarle los viajes. Los enlaces seguirán saliendo por WhatsApp.',
            textoAceptar: 'Desconectar',
            enviar: async () => {
                await window.Api.pedir('/api/transportistas/' + t.idTransportista + '/telegram', {metodo: 'DELETE'});
                return true;
            }
        });
        if (acepto) {
            window.Ui.aviso('Telegram desconectado');
            cargar();
        }
    }

    // wa.me pide el número con código de país y solo dígitos. Un celular peruano de 9 dígitos se completa con 51.
    function numeroWhatsapp(telefono) {
        let digitos = String(telefono || '').replace(/\D/g, '').replace(/^00/, '');
        if (digitos.length === 9 && digitos.startsWith('9')) {
            digitos = '51' + digitos;
        }
        return digitos.length >= 8 ? digitos : null;
    }

    function actualizarBoton() {
        const boton = $('accion-principal');
        boton.classList.toggle('oculto', !puedeEscribir);
        boton.textContent = pestanaActual === 0 ? 'Registrar transportista' : 'Registrar vehículo';
    }

    async function cargar() {
        window.Ui.errorDePagina('');
        try {
            let telegram;
            [transportistas, vehiculos, telegram] = await Promise.all([
                window.Api.pedir('/api/transportistas'), window.Api.pedir('/api/vehiculos'),
                window.Api.pedir('/api/transportistas/telegram').catch(() => ({conectados: []}))]);
            conTelegram = new Set(telegram.conectados);
            filtrosVehiculos.opciones('transportista', window.Ui.opcionesUnicas(vehiculos, (v) => v.idTransportista,
                (v) => nombreDe(v.idTransportista)));
            pintarTransportistas();
            pintarVehiculos();
            pintarResumen();
        } catch (error) {
            window.Ui.errorDePagina(error.message);
        }
    }

    const pestanasTransporte = window.Ui.pestanas($('pestanas'), [
        {texto: 'Transportistas', vista: vistaTransportistas, alActivar: () => { pestanaActual = 0; actualizarBoton(); }},
        {texto: 'Vehículos', vista: vistaVehiculos, alActivar: () => { pestanaActual = 1; actualizarBoton(); }}
    ]);
    $('accion-principal').addEventListener('click', () => pestanaActual === 0 ? registrarTransportista(null) : registrarVehiculo());
    window.Ui.alReintentar(cargar);
    cargar();
})();
