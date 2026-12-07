'use strict';

/**
 * Captcha «Desliza la pieza»: el servidor manda una vista aérea de parcelas con un hueco y la pieza recortada. La
 * persona la desliza con el control de abajo (mouse, dedo o flechas del teclado) hasta que encaje, y al enviar el
 * formulario va hasta dónde la dejó. La posición del hueco nunca llega al navegador.
 */
window.Captcha = (function () {
    const NS = 'http://www.w3.org/2000/svg';
    const INCORRECTO = 'La pieza no encaja';

    const el = (etiqueta, clase, texto) => {
        const e = document.createElement(etiqueta);
        if (clase) {
            e.className = clase;
        }
        if (texto !== undefined) {
            e.textContent = texto;
        }
        return e;
    };

    function svg(etiqueta, atributos) {
        const e = document.createElementNS(NS, etiqueta);
        for (const [clave, valor] of Object.entries(atributos)) {
            e.setAttribute(clave, valor);
        }
        return e;
    }

    /** Icono de trazos (sin estilos en línea, por la CSP). */
    function icono(trazos, clase) {
        const dibujo = svg('svg', {viewBox: '0 0 24 24', width: 20, height: 20, fill: 'none', stroke: 'currentColor',
            'stroke-width': 2, 'stroke-linecap': 'round', 'stroke-linejoin': 'round', 'aria-hidden': 'true',
            class: clase || ''});
        for (const d of trazos) {
            dibujo.appendChild(svg('path', {d}));
        }
        return dibujo;
    }

    const ICONOS = {
        escudo: ['M12 3l7 3v5c0 4.5-3 8.3-7 10-4-1.7-7-5.5-7-10V6l7-3z', 'M9 12l2 2 4-4'],
        otro: ['M21 12a9 9 0 0 1-15.5 6.2', 'M3 12a9 9 0 0 1 15.5-6.2', 'M18 3v3.5h-3.5', 'M6 21v-3.5h3.5']
    };

    /**
     * @param contenedor elemento vacío donde va el captcha
     * @returns {{cargar: function(): Promise<void>, respuesta: function(): ?{idReto: string, posicion: number},
     *           error: function(?string): void}}
     */
    function crear(contenedor) {
        contenedor.replaceChildren();
        contenedor.classList.add('captcha');
        const id = 'captcha-' + Math.random().toString(36).slice(2, 8);

        const cabecera = el('div', 'captcha__cabecera');
        const textos = el('div');
        const titulo = el('p', 'captcha__titulo', 'Verificación de seguridad');
        titulo.id = id + '-titulo';
        const instruccion = el('p', 'captcha__instruccion', 'Desliza la pieza hasta que encaje en el hueco.');
        instruccion.id = id + '-instruccion';
        textos.append(titulo, instruccion);
        cabecera.append(icono(ICONOS.escudo, 'captcha__escudo'), textos);

        // Lienzo SVG: la pieza se mueve cambiando su atributo x (la CSP no deja estilos en línea).
        const lienzo = svg('svg', {class: 'captcha__lienzo', viewBox: '0 0 300 150', role: 'img',
            'aria-label': 'Vista aérea de parcelas con un hueco y una pieza para encajar'});
        const fondo = svg('image', {x: 0, y: 0, width: 300, height: 150, preserveAspectRatio: 'none'});
        const pieza = svg('image', {class: 'captcha__pieza', x: 0, y: 0, width: 48, height: 48});
        lienzo.append(fondo, pieza);
        const marco = el('div', 'captcha__marco');
        marco.appendChild(lienzo);

        const deslizador = el('input', 'captcha__deslizador');
        deslizador.type = 'range';
        deslizador.min = '0';
        deslizador.value = '0';
        deslizador.step = '1';
        deslizador.disabled = true;
        deslizador.setAttribute('aria-labelledby', titulo.id);

        const cuerpo = el('div', 'captcha__cuerpo');
        cuerpo.append(marco, deslizador);

        const ayuda = el('span', 'captcha__ayuda', 'También con las flechas del teclado.');
        ayuda.id = id + '-ayuda';
        deslizador.setAttribute('aria-describedby', instruccion.id + ' ' + ayuda.id);
        const otro = el('button', 'captcha__otro');
        otro.type = 'button';
        otro.append(icono(ICONOS.otro), document.createTextNode('Otro reto'));
        const pie = el('div', 'captcha__pie');
        pie.append(ayuda, otro);

        const error = el('span', 'campo__error captcha__error oculto');
        error.setAttribute('role', 'alert');
        contenedor.append(cabecera, cuerpo, pie, error);

        let reto = null;
        let movido = false;

        function mover() {
            pieza.setAttribute('x', deslizador.value);
            deslizador.setAttribute('aria-valuetext', 'Pieza a ' + deslizador.value + ' de ' + deslizador.max);
        }

        function mostrarError(mensaje) {
            contenedor.classList.toggle('captcha--error', Boolean(mensaje));
            error.textContent = mensaje || '';
            error.classList.toggle('oculto', !mensaje);
        }

        async function cargar() {
            mostrarError(null);
            otro.disabled = true;
            deslizador.disabled = true;
            contenedor.classList.add('captcha--cargando');
            try {
                reto = await window.Api.pedir('/api/auth/captcha', {metodo: 'POST', sinRedireccion: true});
                lienzo.setAttribute('viewBox', '0 0 ' + reto.ancho + ' ' + reto.alto);
                fondo.setAttribute('width', reto.ancho);
                fondo.setAttribute('height', reto.alto);
                fondo.setAttribute('href', 'data:image/png;base64,' + reto.fondo);
                pieza.setAttribute('width', reto.ladoPieza);
                pieza.setAttribute('height', reto.ladoPieza);
                pieza.setAttribute('y', reto.alturaPieza);
                pieza.setAttribute('href', 'data:image/png;base64,' + reto.pieza);
                deslizador.max = String(reto.ancho - reto.ladoPieza);
                deslizador.value = '0';
                movido = false;
                mover();
                deslizador.disabled = false;
            } catch (e) {
                reto = null;
                mostrarError('No se pudo cargar el reto. Pulsa «Otro reto».');
            } finally {
                otro.disabled = false;
                contenedor.classList.remove('captcha--cargando');
            }
        }

        deslizador.addEventListener('input', () => {
            movido = true;
            mover();
            mostrarError(null);
        });
        otro.addEventListener('click', cargar);

        return {
            cargar,
            /** null si el reto no cargó o si la pieza no se movió. */
            respuesta: () => reto && movido ? {idReto: reto.idReto, posicion: Number(deslizador.value)} : null,
            error: (mensaje) => {
                mostrarError(mensaje);
                if (mensaje && !deslizador.disabled) {
                    deslizador.focus();
                }
            }
        };
    }

    /** ¿El servidor rechazó el captcha? (y no la clave u otra cosa). */
    function esError(error) {
        return error.estado === 400 && typeof error.message === 'string' && error.message.startsWith(INCORRECTO);
    }

    return {crear, esError};
})();
