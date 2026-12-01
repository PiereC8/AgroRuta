// Muestra los avisos de SENAMHI de un envío (pantalla Envíos y página del conductor). El nivel se lee por su símbolo,
// su número y su nombre: no depende del color.
'use strict';

window.Clima = (function () {
    const SIMBOLOS = {2: '▲', 3: '▲▲', 4: '▲▲▲'};

    function linea(texto, clase) {
        const p = document.createElement('p');
        p.className = clase || '';
        p.textContent = texto;
        return p;
    }

    function detalle(aviso, alcance) {
        const partes = [(SIMBOLOS[aviso.nivel] || '') + ' Nivel ' + aviso.nivel + ' (' + aviso.color + '): '
            + aviso.titulo + '.'];
        if (alcance !== 'DESTINO') {
            partes.push(aviso.kmHastaZona === 0 ? 'El vehículo ya está en la zona.'
                : 'Empieza a unos ' + Math.max(1, Math.round(aviso.kmHastaZona)) + ' km.');
        }
        if (aviso.descripcion) {
            partes.push(aviso.descripcion);
        }
        if (aviso.recomendacion) {
            partes.push('Recomendación: ' + aviso.recomendacion);
        }
        if (aviso.desactualizado) {
            partes.push('(Este pronóstico puede estar desactualizado.)');
        }
        return partes.join(' ');
    }

    // Reemplaza el contenido de la caja. Si el servicio está apagado, la deja vacía.
    function pintar(caja, datos) {
        caja.replaceChildren();
        caja.classList.add('clima');
        if (datos.estado === 'DESACTIVADO') {
            return;
        }
        const titulo = document.createElement('h3');
        titulo.textContent = 'Clima en la ruta';
        caja.append(titulo, linea(datos.mensaje, datos.estado === 'SIN_AVISOS' ? 'aviso' : 'aviso aviso--atencion'));
        for (const aviso of datos.avisos) {
            caja.append(linea(detalle(aviso, datos.alcance),
                aviso.nivel >= 4 ? 'aviso aviso--error' : 'aviso aviso--atencion'));
        }
        if (datos.avisos.length > 0) {
            caja.append(linea('Fuente: SENAMHI', 'suave'));
        }
    }

    return {pintar};
})();
