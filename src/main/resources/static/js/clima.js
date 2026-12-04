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

    // FENIA pide mostrar «Datos: FENIA · Balexus» con un enlace a su página.
    function atribucionFenia() {
        const p = linea('Datos: ', 'suave');
        const enlace = document.createElement('a');
        enlace.href = 'https://balexus.com/fenia';
        enlace.target = '_blank';
        enlace.rel = 'noopener noreferrer';
        enlace.textContent = 'FENIA · Balexus';
        p.append(enlace);
        return p;
    }

    const NOMBRES = {2: 'Amarillo', 3: 'Naranja', 4: 'Rojo'};

    // Tarjeta de un aviso, con el mismo aspecto que la página del clima de integraciones. Si solo se revisó el destino,
    // no se habla de kilómetros. La descripción y la recomendación quedan plegadas para no alargar la ventana.
    function tarjeta(aviso, alcance) {
        const item = document.createElement('div');
        item.className = 'clima-aviso clima-aviso--' + aviso.nivel;
        const nivel = linea((SIMBOLOS[aviso.nivel] || '') + ' Nivel ' + aviso.nivel + ' · '
            + (aviso.color || NOMBRES[aviso.nivel] || ''), 'clima-aviso__nivel');
        const titulo = document.createElement('strong');
        titulo.textContent = aviso.titulo;
        item.append(nivel, titulo);
        if (alcance !== 'DESTINO') {
            item.append(linea(aviso.kmHastaZona === 0 ? 'El vehículo ya está en la zona.'
                : 'Empieza a unos ' + Math.max(1, Math.round(aviso.kmHastaZona)) + ' km.', 'clima-aviso__dato'));
        }
        if (aviso.desactualizado) {
            item.append(linea('Este pronóstico puede estar desactualizado.', 'suave'));
        }
        if (aviso.descripcion || aviso.recomendacion) {
            const mas = document.createElement('details');
            const resumen = document.createElement('summary');
            resumen.textContent = 'Ver detalle y recomendación';
            mas.append(resumen);
            if (aviso.descripcion) {
                mas.append(linea(aviso.descripcion));
            }
            if (aviso.recomendacion) {
                mas.append(linea('Recomendación: ' + aviso.recomendacion));
            }
            item.append(mas);
        }
        return item;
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
        // Verde sin avisos, amarillo con niveles 2 y 3, rojo con un nivel 4 (el texto dice lo mismo que el color).
        const mayor = Math.max(0, ...datos.avisos.map((a) => a.nivel));
        const tono = datos.estado === 'SIN_AVISOS' || mayor === 0 ? 'libre' : mayor >= 4 ? 'peligro' : 'cuidado';
        caja.append(titulo, linea((mayor ? SIMBOLOS[mayor] + ' ' : '✓ ') + datos.mensaje,
            'clima-veredicto clima-veredicto--' + tono));
        for (const aviso of datos.avisos) {
            caja.append(tarjeta(aviso, datos.alcance));
        }
        if (datos.avisos.length > 0) {
            const fuentes = [...new Set(datos.avisos.map((a) => a.fuente || 'SENAMHI'))];
            caja.append(linea('Fuente: ' + fuentes.join(' y '), 'suave'));
            if (fuentes.some((f) => f.includes('FENIA'))) {
                caja.append(atribucionFenia());
            }
        }
    }

    return {pintar};
})();
