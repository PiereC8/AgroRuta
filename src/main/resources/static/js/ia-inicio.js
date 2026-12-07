// IA en el Inicio: «Lo que pide atención hoy» (resumen de alertas, Dueño y Operador) y «Hoy conviene vender» (solo
// Dueño). Las alertas y el orden de los lotes los calcula el sistema; la IA solo los resume en palabras. Ambas se
// actualizan cada 30 minutos en el servidor, así que abrir el Inicio varias veces no gasta consultas.
// Todo se pinta con textContent: lo que escribe la IA nunca se trata como HTML.
'use strict';

(function () {
    const el = window.Ui.el;
    const dueno = (window.Api.usuario() || {}).rolUsuario === 'DUENO';
    const TONOS = {ALTA: 'error', MEDIA: 'espera', BAJA: 'neutro'};
    const NOMBRES = {ALTA: 'Alta', MEDIA: 'Media', BAJA: 'Baja'};

    function hora(texto) {
        return new Date(texto).toLocaleTimeString('es-PE', {hour: '2-digit', minute: '2-digit'});
    }

    function pie(datos) {
        return el('p', 'suave ia-tarjeta__pie', 'Actualizado a las ' + hora(datos.generado)
            + (datos.simulado ? ' · respuesta de prueba (sin IA real)' : ' · resumen escrito con IA; revisa los datos'));
    }

    function pintarAlertas(caja, datos) {
        caja.replaceChildren(el('h2', null, 'Lo que pide atención hoy'));
        caja.appendChild(el('p', 'ia-tarjeta__resumen', datos.resumen));
        if (datos.alertas.length) {
            const lista = el('ul', 'ia-lista');
            for (const a of datos.alertas) {
                const li = el('li', 'ia-lista__fila');
                const texto = el('a', null, a.texto);
                texto.href = a.enlace;
                li.append(window.Ui.etiqueta(NOMBRES[a.prioridad] || a.prioridad, TONOS[a.prioridad]),
                    el('strong', null, a.tema), texto);
                lista.appendChild(li);
            }
            caja.appendChild(lista);
        }
        caja.appendChild(pie(datos));
    }

    function pintarVenta(caja, datos) {
        caja.replaceChildren(el('h2', null, 'Hoy conviene vender'));
        caja.appendChild(el('p', 'ia-tarjeta__resumen', datos.explicacion));
        if (datos.sugerencias.length) {
            const lista = el('ol', 'ia-lista ia-lista--venta');
            for (const s of datos.sugerencias) {
                const li = el('li', 'ia-lista__fila');
                const cabeza = el('strong', null, s.producto + ' → ' + s.destino);
                const detalle = el('span', 'suave', window.Ui.kilos(s.kgDisponibles) + ' libres · '
                    + s.dias + (s.dias === 1 ? ' día' : ' días') + ' desde la cosecha · ganancia neta '
                    + window.Ui.dinero(s.gananciaNeta));
                li.append(cabeza, detalle);
                if (s.urgente) {
                    li.appendChild(window.Ui.etiqueta('Moverlo pronto', 'espera'));
                }
                lista.appendChild(li);
            }
            caja.appendChild(lista);
            const ir = el('a', 'boton boton-secundario', 'Ver lotes y cotizar');
            ir.href = '/lotes.html';
            caja.appendChild(ir);
        }
        caja.appendChild(pie(datos));
    }

    async function cargar(caja, ruta, pintar, titulo) {
        caja.replaceChildren(el('h2', null, titulo), el('p', 'suave', 'Revisando…'));
        caja.setAttribute('aria-busy', 'true');
        try {
            pintar(caja, await window.Api.pedir(ruta));
        } catch (error) {
            caja.replaceChildren(el('h2', null, titulo), el('p', 'suave', 'No se pudo cargar: ' + error.message));
        } finally {
            caja.removeAttribute('aria-busy');
        }
    }

    const alertas = document.getElementById('ia-alertas');
    const venta = document.getElementById('ia-vender');
    if (alertas) {
        cargar(alertas, '/api/asistente/alertas', pintarAlertas, 'Lo que pide atención hoy');
    }
    if (venta) {
        venta.classList.toggle('oculto', !dueno);
        document.getElementById('rejilla-ia').classList.toggle('rejilla-ia--una', !dueno);
        if (dueno) {
            cargar(venta, '/api/asistente/hoy-conviene', pintarVenta, 'Hoy conviene vender');
        }
    }
})();
