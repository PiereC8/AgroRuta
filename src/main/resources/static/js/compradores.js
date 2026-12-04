// RFF-04: pantalla Compradores (lista, registrar y editar).
'use strict';

(function () {
    if (!window.Estructura.montar({activo: 'compradores', titulo: () => 'Compradores'})) {
        return;
    }

    const $ = (id) => document.getElementById(id);
    const TIPOS = {MAYORISTA: 'Mayorista', MERCADO: 'Mercado', EMPRESA: 'Empresa'};
    const MEDIOS = {PRESENCIAL: 'En persona', MENSAJE: 'Por mensaje (WhatsApp, correo…)'};
    // Ley 29733: el mismo texto que ConstanciaConsentimiento.TEXTO_VIGENTE (versión 1). Se le lee a la persona.
    const TEXTO_AUTORIZACION = 'Autorizo a este negocio a consultar mi DNI o RUC en RENIEC o SUNAT, a través del '
        + 'servicio de consulta que usa AgroRuta, solo para comprobar mi nombre al venderme y emitir mis comprobantes. '
        + 'No se usará para otra cosa. Puedo retirar esta autorización cuando quiera (Ley 29733, de protección de '
        + 'datos personales).';

    function documentoValido(valor) {
        return !valor || /^(\d{8}|\d{11})$/.test(valor)
            ? null : 'Escribe un DNI de 8 dígitos o un RUC de 11 dígitos, sin espacios.';
    }

    function telefonoValido(valor) {
        return !valor || /^[0-9+() -]{6,20}$/.test(valor) ? null : 'Escribe solo números, por ejemplo 987654321.';
    }

    function documentoConTipo(c) {
        if (!c.documentoComprador) {
            return '—';
        }
        return (c.documentoComprador.length === 11 ? 'RUC ' : 'DNI ') + c.documentoComprador
            + (c.verificado ? ' ✓ verificado' : '');
    }

    // Pregunta a RENIEC o SUNAT y llena el formulario. Nada se guarda todavía.
    async function buscarDocumento(documento, entradas) {
        const mal = documento ? documentoValido(documento) : 'Escribe primero el DNI o el RUC.';
        if (mal) {
            return mal;
        }
        // El RUC de una empresa (empieza en 20) es público; el DNI y el RUC de una persona piden su autorización.
        if (!/^20\d{9}$/.test(documento) && !entradas.get('autorizado').entrada.checked) {
            return 'Marca primero que la persona autorizó usar sus datos.';
        }
        const origen = documento.length === 11 ? 'SUNAT' : 'RENIEC';
        // Lo que escribió el usuario se manda para comparar con lo oficial antes de reemplazarlo.
        const nombreEscrito = entradas.get('nombreComprador').entrada.value.trim();
        const ciudad = entradas.get('ciudadComprador').entrada.value.trim();
        const r = await window.Api.pedir('/api/compradores/consultar-documento', {metodo: 'POST', cuerpo: {
            documento, autorizado: entradas.get('autorizado').entrada.checked, nombreEscrito, ciudad}});
        if (r.estado === 'DESACTIVADO') {
            return 'La consulta a RENIEC y SUNAT no está conectada: escribe los datos a mano.';
        }
        if (r.estado === 'NO_DISPONIBLE') {
            return 'Ahora no se puede consultar. Escribe los datos a mano: se guardará sin verificar.';
        }
        if (r.estado === 'NO_ENCONTRADO') {
            return origen + ' no tiene registrado ese documento. Revisa que esté bien escrito.';
        }
        const llenar = (id, valor) => {
            const entrada = entradas.get(id).entrada;
            entrada.value = valor;
            entrada.dispatchEvent(new Event('input'));
        };
        llenar('nombreComprador', r.nombre);
        if (r.ciudad && !entradas.get('ciudadComprador').entrada.value.trim()) {
            llenar('ciudadComprador', r.ciudad);
        }
        const lineas = [(r.simulado ? 'Dato SIMULADO, no es de ' + origen + ': ' : 'Datos de ' + origen + ': ')
            + r.nombre + (r.nombre.endsWith('.') ? '' : '.')];
        if (r.nombreCoincide === true) {
            lineas.push('✓ Coincide con el nombre que escribiste.');
        } else if (r.nombreCoincide === false) {
            lineas.push('⚠ No coincide con «' + nombreEscrito + '». Revisa que sea la misma persona o empresa: se guardará el '
                + 'nombre oficial.');
        }
        if (r.estadoSunat) {
            lineas.push((r.observacionSunat ? '⚠ ' + r.observacionSunat + '.' : '✓ RUC activo y habido.')
                + ' (Estado: ' + r.estadoSunat + (r.condicionSunat ? ', ' + r.condicionSunat : '') + ')');
        }
        if (r.representante) {
            lineas.push('Representante legal: ' + r.representante.nombre
                + (r.representante.cargo ? ' (' + r.representante.cargo + ')' : '') + '.');
        }
        if (r.locales && r.locales.length > 0) {
            lineas.push('Locales declarados a SUNAT: ' + r.locales.length + '.');
            for (const l of r.locales.slice(0, 4)) {
                lineas.push('• ' + (l.tipo ? l.tipo + ': ' : '') + l.direccion
                    + (l.distrito ? ' (' + [l.distrito, l.provincia].filter(Boolean).join(', ') + ')' : ''));
            }
            const donde = ciudad || r.ciudad;
            if (r.localEnCiudad === true) {
                lineas.push('✓ Tiene un local en ' + donde + '.');
            } else if (r.localEnCiudad === false) {
                lineas.push('⚠ Ningún local está en ' + donde + ': confirma la dirección de entrega con el comprador.');
            }
        }
        return lineas.join('\n');
    }

    // Sin comprador: registrar uno nuevo. Con comprador: corregir sus datos (por ejemplo, agregarle el DNI o RUC).
    async function registrar(actual) {
        const editar = Boolean(actual && actual.idComprador);
        const c = editar ? actual : {};
        const creado = await window.Ui.panel({
            titulo: editar ? 'Editar comprador' : 'Registrar comprador',
            textoEnviar: editar ? 'Guardar cambios' : 'Registrar comprador',
            campos: [
                {id: 'nombreComprador', etiqueta: 'Nombre', tipo: 'texto', requerido: true, valor: c.nombreComprador},
                {id: 'tipoComprador', etiqueta: 'Tipo de comprador', tipo: 'select', requerido: true,
                    valor: c.tipoComprador, opciones: Object.entries(TIPOS).map(([valor, texto]) => ({valor, texto}))},
                {id: 'documentoComprador', etiqueta: 'Documento', tipo: 'texto', validar: documentoValido,
                    valor: c.documentoComprador,
                    accion: {texto: 'Buscar en RENIEC o SUNAT', alPulsar: buscarDocumento},
                    ayuda: 'DNI (8 dígitos) o RUC (11 dígitos). Con RUC se emite factura; sin documento, boleta. '
                        + 'Para cobrar S/ 700 o más hace falta el documento.'},
                {id: 'autorizado', etiqueta: 'La persona autorizó consultar sus datos', tipo: 'casilla',
                    valor: c.autorizado,
                    ayuda: 'Léele este texto y marca solo si acepta: «' + TEXTO_AUTORIZACION + '» Para el RUC de una '
                        + 'empresa (empieza en 20) no hace falta. Sin marcarla, se guarda sin verificar. Queda una '
                        + 'constancia con la fecha, tu usuario y el medio.'},
                {id: 'medio', etiqueta: 'Cómo autorizó (o retiró) el permiso', tipo: 'select',
                    opciones: Object.entries(MEDIOS).map(([valor, texto]) => ({valor, texto})),
                    ayuda: 'Hace falta si marcas o desmarcas la casilla de arriba.'},
                {id: 'telefonoComprador', etiqueta: 'Teléfono', tipo: 'telefono', validar: telefonoValido,
                    valor: c.telefonoComprador},
                // RF-07 / RFF-04: correo opcional; si se llena, al despachar le llega su enlace (RF-14).
                {id: 'correoComprador', etiqueta: 'Correo', tipo: 'correo', valor: c.correoComprador,
                    ayuda: 'Opcional. Al despachar su pedido le llega solo el enlace para seguirlo en el mapa.'},
                {id: 'ciudadComprador', etiqueta: 'Ciudad', tipo: 'texto', requerido: true, valor: c.ciudadComprador}
            ],
            enviar: async (valores) => {
                const guardar = (sinVerificar) => window.Api.pedir('/api/compradores'
                    + (editar ? '/' + c.idComprador : ''), {
                    metodo: editar ? 'PUT' : 'POST',
                    cuerpo: {
                        nombreComprador: valores.nombreComprador,
                        tipoComprador: valores.tipoComprador,
                        documentoComprador: valores.documentoComprador || null,
                        telefonoComprador: valores.telefonoComprador || null,
                        correoComprador: valores.correoComprador || null,
                        ciudadComprador: valores.ciudadComprador,
                        autorizado: valores.autorizado,
                        medio: valores.medio || null,
                        sinVerificar
                    }
                });
                try {
                    return await guardar(false);
                } catch (error) {
                    // 422: el padrón no tiene ese documento (puede ser un error al escribirlo) o SUNAT observa el RUC.
                    if (error.estado === 422 && window.confirm(error.message + '. ¿Guardarlo de todos modos?')) {
                        return guardar(true);
                    }
                    throw error;
                }
            }
        });
        if (creado) {
            window.Ui.aviso(editar ? 'Datos del comprador guardados' : 'Comprador registrado');
            cargar();
        }
    }

    // Ley 29733: muestra cuándo autorizó o retiró el permiso, quién lo registró, por qué medio y el texto exacto.
    async function verConstancias(c) {
        let constancias;
        try {
            constancias = await window.Api.pedir('/api/compradores/' + c.idComprador + '/constancias');
        } catch (error) {
            window.Ui.aviso(error.message, 'error');
            return;
        }
        const caja = document.createElement('div');
        if (constancias.length === 0) {
            caja.append(Object.assign(document.createElement('p'), {
                textContent: 'No hay constancias: esta persona no ha autorizado que se consulten sus datos.'}));
        }
        for (const k of constancias) {
            const bloque = document.createElement('section');
            bloque.className = 'constancia';
            const titulo = document.createElement('h3');
            titulo.textContent = (k.accion === 'OTORGA' ? 'Autorizó' : 'Retiró la autorización') + ' — '
                + window.Ui.fecha(k.registradaEn);
            const datos = document.createElement('p');
            datos.className = 'suave';
            datos.textContent = 'Medio: ' + (MEDIOS[k.medio] || k.medio) + '. Registró: ' + k.registradaPor + '. '
                + (k.documento ? 'Documento: ' + k.documento + '. ' : '') + 'Texto versión ' + k.versionTexto + '.';
            const texto = document.createElement('blockquote');
            texto.textContent = k.texto;
            bloque.append(titulo, datos, texto);
            caja.append(bloque);
        }
        await window.Ui.detalle({titulo: 'Constancias de ' + c.nombreComprador, contenido: caja});
    }

    // RFF-23: búsqueda y filtros de compradores, en el navegador.
    let compradores = [];
    const filtros = window.Ui.barraFiltros($('barra-filtros'), [
        {id: 'texto', tipo: 'busqueda', etiqueta: 'Buscar', marcador: 'Nombre, DNI/RUC, teléfono o correo…'},
        {id: 'tipo', tipo: 'select', etiqueta: 'Tipo', opciones: Object.entries(TIPOS)},
        {id: 'ciudad', tipo: 'select', etiqueta: 'Ciudad', todos: 'Todas'},
        // Sin DNI o RUC no se le puede cobrar S/ 700 o más (comprobante).
        {id: 'documento', tipo: 'select', etiqueta: 'Documento',
            opciones: [['DNI', 'Con DNI'], ['RUC', 'Con RUC'], ['NINGUNO', 'Sin documento']]},
        // Sin correo no le llega solo el enlace de seguimiento al despachar.
        {id: 'correo', tipo: 'select', etiqueta: 'Correo', opciones: [['SI', 'Con correo'], ['NO', 'Sin correo']]}
    ], pintar);

    function tipoDocumento(c) {
        if (!c.documentoComprador) {
            return 'NINGUNO';
        }
        return c.documentoComprador.length === 11 ? 'RUC' : 'DNI';
    }

    function pintar() {
        const f = filtros.valores();
        const visibles = compradores.filter((c) => window.Ui.coincide(f.texto, c.nombreComprador, c.documentoComprador,
                c.telefonoComprador, c.correoComprador, c.ciudadComprador)
            && (!f.tipo || c.tipoComprador === f.tipo)
            && (!f.ciudad || c.ciudadComprador === f.ciudad)
            && (!f.documento || tipoDocumento(c) === f.documento)
            && (!f.correo || (f.correo === 'SI') === Boolean(c.correoComprador)));
        filtros.contar(visibles.length, compradores.length);
        const filtrando = Object.values(f).some(Boolean);
        window.Ui.tabla($('lista'), [
            {titulo: 'Nombre', clase: 'largo', valor: (c) => c.nombreComprador},
            {titulo: 'Tipo', valor: (c) => TIPOS[c.tipoComprador] || c.tipoComprador},
            {titulo: 'Documento', valor: documentoConTipo},
            {titulo: 'Ciudad', clase: 'largo', valor: (c) => c.ciudadComprador},
            {titulo: 'Teléfono', valor: (c) => c.telefonoComprador},
            {titulo: 'Correo', clase: 'largo', valor: (c) => c.correoComprador || '—'}
        ], visibles, {
            acciones: (c) => [window.Ui.boton('Editar', 'boton-secundario', () => registrar(c)),
                window.Ui.boton('Constancias', 'boton-secundario', () => verConstancias(c))],
            vacio: filtrando
                ? {titulo: 'Ningún comprador coincide', texto: 'Cambia la búsqueda o pulsa «Limpiar».'}
                : {titulo: 'Aún no hay compradores', texto: 'Registra a quien le vendes para poder crear sus pedidos.'}
        });
    }

    async function cargar() {
        window.Ui.errorDePagina('');
        try {
            compradores = await window.Api.pedir('/api/compradores');
            filtros.opciones('ciudad', window.Ui.opcionesUnicas(compradores, (c) => c.ciudadComprador));
            pintar();
        } catch (error) {
            window.Ui.errorDePagina(error.message);
        }
    }

    $('accion-principal').classList.remove('oculto');
    $('accion-principal').addEventListener('click', registrar);
    window.Ui.alReintentar(cargar);
    cargar();
})();
