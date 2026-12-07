'use strict';

/**
 * Captcha «Desliza la pieza»: el servidor manda una vista aérea de parcelas con un hueco y la pieza recortada. La
 * persona la desliza con el control de abajo (mouse, dedo o flechas del teclado) hasta que encaje. Al soltarla se
 * verifica en el servidor y, si encaja, se muestra «Verificación completada» y se recibe un pase de un solo uso para
 * el formulario. La posición del hueco nunca llega al navegador.
 */
window.Captcha = (function () {
    const NS = 'http://www.w3.org/2000/svg';
    /** Comienzo de los mensajes con que el servidor rechaza el captcha (ReglasCaptcha). */
    const RECHAZOS = ['La pieza no encaja', 'La verificación venció', 'Completa la verificación'];
    /** Si el servidor está arrancando, se reintenta hasta este tiempo antes de rendirse. */
    const ESPERA_CARGA_MS = 150000;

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
        listo: ['M20 6L9 17l-5-5'],
        otro: ['M21 12a9 9 0 0 1-15.5 6.2', 'M3 12a9 9 0 0 1 15.5-6.2', 'M18 3v3.5h-3.5', 'M6 21v-3.5h3.5']
    };

    /**
     * @param contenedor elemento vacío donde va el captcha
     * @returns {{cargar: function(): Promise<void>, respuesta: function(): ?{idReto: string, posicion: number},
     *           error: function(?string): void}}
     */
    /**
     * @param contenedor elemento vacío donde va el captcha
     * @returns {{cargar: function(): Promise<void>, pase: function(): Promise<?string>,
     *           error: function(?string): void}}
     */
    function crear(contenedor) {
        contenedor.replaceChildren();
        contenedor.classList.add('captcha', 'captcha--cargando');
        const id = 'captcha-' + Math.random().toString(36).slice(2, 8);

        const cabecera = el('div', 'captcha__cabecera');
        const textos = el('div');
        const titulo = el('p', 'captcha__titulo', 'Verificación de seguridad');
        titulo.id = id + '-titulo';
        const instruccion = el('p', 'captcha__instruccion');
        instruccion.id = id + '-instruccion';
        instruccion.setAttribute('aria-live', 'polite');
        textos.append(titulo, instruccion);
        cabecera.append(icono(ICONOS.escudo, 'captcha__escudo'), textos);

        // Lienzo SVG: la pieza se mueve cambiando su atributo x (la CSP no deja estilos en línea).
        const lienzo = svg('svg', {class: 'captcha__lienzo', viewBox: '0 0 300 150', role: 'img',
            'aria-label': 'Vista aérea de parcelas con un hueco y una pieza para encajar'});
        const fondo = svg('image', {x: 0, y: 0, width: 300, height: 150, preserveAspectRatio: 'none'});
        const pieza = svg('image', {class: 'captcha__pieza', x: 0, y: 0, width: 48, height: 48});
        lienzo.append(fondo, pieza);
        const estado = el('div', 'captcha__estado');
        estado.append(el('span', 'giro'), el('span', null, 'Cargando verificación…'));
        const sello = el('div', 'captcha__sello');
        sello.append(icono(ICONOS.listo), el('span', null, 'Verificación completada'));
        const marco = el('div', 'captcha__marco');
        marco.append(lienzo, estado, sello);

        const deslizador = el('input', 'captcha__deslizador');
        deslizador.type = 'range';
        deslizador.min = '0';
        deslizador.value = '0';
        deslizador.step = '1';
        deslizador.disabled = true;
        deslizador.setAttribute('aria-labelledby', titulo.id);

        const cuerpo = el('div', 'captcha__cuerpo');
        cuerpo.append(marco, deslizador);

        const ayuda = el('span', 'captcha__ayuda');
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
        let pase = null;
        let porTeclado = false;
        let espera = null;
        let vencimiento = null;
        let verificando = null;
        let cargando = null;

        function poner(instruir, ayudar) {
            instruccion.textContent = instruir;
            ayuda.textContent = ayudar;
        }

        function mover() {
            pieza.setAttribute('x', deslizador.value);
            deslizador.setAttribute('aria-valuetext', 'Pieza a ' + deslizador.value + ' de ' + deslizador.max);
        }

        function mostrarError(mensaje) {
            contenedor.classList.toggle('captcha--error', Boolean(mensaje));
            error.textContent = mensaje || '';
            error.classList.toggle('oculto', !mensaje);
        }

        function olvidar() {
            pase = null;
            clearTimeout(espera);
            clearTimeout(vencimiento);
            contenedor.classList.remove('captcha--verificado');
        }

        async function pedirReto() {
            const limite = Date.now() + ESPERA_CARGA_MS;
            for (;;) {
                try {
                    return await window.Api.pedir('/api/auth/captcha', {metodo: 'POST', sinRedireccion: true});
                } catch (e) {
                    // Sin respuesta o el servidor todavía arrancando: se vuelve a intentar en silencio.
                    const pasajero = !e.estado || e.estado >= 500;
                    if (!pasajero || Date.now() > limite) {
                        throw e;
                    }
                    await new Promise((listo) => setTimeout(listo, 4000));
                }
            }
        }

        function cargar() {
            if (!cargando) {
                cargando = cargarAhora().finally(() => {
                    cargando = null;
                });
            }
            return cargando;
        }

        async function cargarAhora() {
            olvidar();
            mostrarError(null);
            otro.disabled = true;
            deslizador.disabled = true;
            contenedor.classList.add('captcha--cargando');
            poner('Preparando la verificación…', '');
            try {
                reto = await pedirReto();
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
                poner('Desliza la pieza hasta que encaje en el hueco.', 'También con las flechas del teclado.');
            } catch (e) {
                reto = null;
                poner('No se pudo cargar la verificación.', '');
                mostrarError('No se pudo cargar la verificación. Pulsa «Otro reto» para intentarlo de nuevo.');
            } finally {
                otro.disabled = false;
                contenedor.classList.remove('captcha--cargando');
            }
        }

        function verificar() {
            clearTimeout(espera);
            if (!reto || !movido || pase || verificando) {
                return verificando;
            }
            verificando = verificarAhora().finally(() => {
                verificando = null;
            });
            return verificando;
        }

        async function verificarAhora() {
            const enviado = reto;
            reto = null; // cada reto sirve para un solo intento
            deslizador.disabled = true;
            otro.disabled = true;
            poner('Verificando…', '');
            try {
                const respuesta = await window.Api.pedir('/api/auth/captcha/verificar', {
                    metodo: 'POST', sinRedireccion: true,
                    cuerpo: {idReto: enviado.idReto, posicion: Number(deslizador.value)}
                });
                pase = respuesta.pase;
                contenedor.classList.add('captcha--verificado');
                poner('Verificación completada. Ya puedes continuar.', '');
                // Antes de que venza el pase, se prepara otro reto.
                vencimiento = setTimeout(async () => {
                    await cargar();
                    mostrarError('La verificación venció. Resuelve la nueva pieza.');
                }, Math.max(respuesta.segundos - 10, 10) * 1000);
            } catch (e) {
                await cargar();
                mostrarError(esError(e) ? e.message : 'No se pudo verificar. Inténtalo de nuevo.');
            } finally {
                otro.disabled = false;
            }
        }

        deslizador.addEventListener('pointerdown', () => {
            porTeclado = false;
        });
        deslizador.addEventListener('keydown', () => {
            porTeclado = true;
        });
        deslizador.addEventListener('input', () => {
            movido = true;
            mover();
            mostrarError(null);
            clearTimeout(espera);
        });
        // Con el mouse o el dedo se verifica al soltar; con el teclado, cuando deja de pulsar las flechas.
        deslizador.addEventListener('change', () => {
            clearTimeout(espera);
            espera = setTimeout(verificar, porTeclado ? 1200 : 0);
        });
        otro.addEventListener('click', cargar);

        return {
            cargar,
            /** El pase para el formulario (se gasta al enviarlo), o null si la verificación no está completa. */
            pase: async () => {
                if (cargando) {
                    await cargando;
                }
                await verificar();
                return pase;
            },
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
        return error.estado === 400 && typeof error.message === 'string'
            && RECHAZOS.some((inicio) => error.message.startsWith(inicio));
    }

    return {crear, esError};
})();
