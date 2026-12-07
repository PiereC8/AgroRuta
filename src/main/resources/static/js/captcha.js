'use strict';

/**
 * Captcha «Gira el camión»: el servidor manda una imagen del campo con una bandera en el borde y el camión empieza
 * mirando a otro lado. La persona lo gira (botones, flechas del teclado o un clic hacia donde quiere que mire) y al
 * enviar el formulario va hacia dónde quedó. La respuesta correcta nunca llega al navegador.
 */
window.Captcha = (function () {
    const NS = 'http://www.w3.org/2000/svg';
    const LADO = 240;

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

    /** Camión visto desde arriba, con la cabina hacia arriba (posición 0). */
    function dibujarCamion() {
        const dibujo = svg('svg', {viewBox: '0 0 ' + LADO + ' ' + LADO, class: 'captcha__camion', 'aria-hidden': 'true'});
        const grupo = svg('g', {});
        const partes = [
            ['rect', {x: 101, y: 92, width: 6, height: 12, rx: 2, fill: '#2b2b2b'}],
            ['rect', {x: 133, y: 92, width: 6, height: 12, rx: 2, fill: '#2b2b2b'}],
            ['rect', {x: 99, y: 128, width: 6, height: 14, rx: 2, fill: '#2b2b2b'}],
            ['rect', {x: 135, y: 128, width: 6, height: 14, rx: 2, fill: '#2b2b2b'}],
            ['rect', {x: 99, y: 146, width: 6, height: 14, rx: 2, fill: '#2b2b2b'}],
            ['rect', {x: 135, y: 146, width: 6, height: 14, rx: 2, fill: '#2b2b2b'}],
            ['rect', {x: 103, y: 112, width: 34, height: 54, rx: 3, fill: '#1f5a33'}],
            ['rect', {x: 105, y: 84, width: 30, height: 26, rx: 6, fill: '#e3a52a'}],
            ['rect', {x: 109, y: 88, width: 22, height: 8, rx: 2, fill: '#d7ebf5'}],
            ['path', {d: 'M120 66 L128 78 L112 78 Z', fill: '#e3a52a'}]
        ];
        for (const [etiqueta, atributos] of partes) {
            grupo.appendChild(svg(etiqueta, atributos));
        }
        dibujo.appendChild(grupo);
        return {dibujo, grupo};
    }

    /**
     * @param contenedor elemento vacío donde va el captcha
     * @returns {{cargar: function(): Promise<void>, respuesta: function(): ?{idReto: string, posicion: number},
     *           error: function(?string): void}}
     */
    function crear(contenedor) {
        contenedor.replaceChildren();
        contenedor.classList.add('captcha');
        const id = 'captcha-' + Math.random().toString(36).slice(2, 8);

        const titulo = el('p', 'campo__etiqueta', 'Gira el camión hasta que apunte a la bandera');
        titulo.id = id + '-titulo';
        const escena = el('div', 'captcha__escena');
        escena.tabIndex = 0;
        escena.setAttribute('role', 'group');
        escena.setAttribute('aria-labelledby', titulo.id);
        const imagen = el('img', 'captcha__campo');
        imagen.alt = 'Campo visto desde arriba, con una bandera en el borde y el camión al centro';
        imagen.width = LADO;
        imagen.height = LADO;
        const camion = dibujarCamion();
        escena.append(imagen, camion.dibujo);

        const izquierda = el('button', 'boton boton-secundario', '↺ Izquierda');
        izquierda.type = 'button';
        izquierda.setAttribute('aria-label', 'Girar el camión a la izquierda');
        const derecha = el('button', 'boton boton-secundario', 'Derecha ↻');
        derecha.type = 'button';
        derecha.setAttribute('aria-label', 'Girar el camión a la derecha');
        const otro = el('button', 'captcha__otro', 'Otro reto');
        otro.type = 'button';
        const controles = el('div', 'captcha__controles');
        controles.append(izquierda, derecha, otro);

        const ayuda = el('span', 'campo__ayuda', 'Usa los botones, las flechas del teclado o toca la bandera.');
        ayuda.id = id + '-ayuda';
        escena.setAttribute('aria-describedby', ayuda.id);
        const error = el('span', 'campo__error oculto');
        error.setAttribute('role', 'alert');
        contenedor.append(titulo, escena, controles, ayuda, error);

        let reto = null;
        let posicion = 0;
        let giro = 0;

        function pintar() {
            camion.grupo.setAttribute('transform', 'rotate(' + giro + ' ' + LADO / 2 + ' ' + LADO / 2 + ')');
        }

        function girar(pasos) {
            if (!reto) {
                return;
            }
            posicion = ((posicion + pasos) % reto.posiciones + reto.posiciones) % reto.posiciones;
            // Se acumula el giro (no se vuelve a 0) para que el camión no dé la vuelta larga.
            giro += pasos * 360 / reto.posiciones;
            pintar();
            mostrarError(null);
        }

        function mostrarError(mensaje) {
            contenedor.classList.toggle('captcha--error', Boolean(mensaje));
            error.textContent = mensaje || '';
            error.classList.toggle('oculto', !mensaje);
        }

        async function cargar() {
            mostrarError(null);
            otro.disabled = true;
            try {
                reto = await window.Api.pedir('/api/auth/captcha', {metodo: 'POST', sinRedireccion: true});
                imagen.src = 'data:image/png;base64,' + reto.imagen;
                posicion = reto.posicionInicial;
                giro = posicion * 360 / reto.posiciones;
                pintar();
            } catch (e) {
                reto = null;
                mostrarError('No se pudo cargar el reto. Pulsa «Otro reto».');
            } finally {
                otro.disabled = false;
            }
        }

        izquierda.addEventListener('click', () => girar(-1));
        derecha.addEventListener('click', () => girar(1));
        otro.addEventListener('click', cargar);
        escena.addEventListener('keydown', (evento) => {
            if (evento.key === 'ArrowLeft' || evento.key === 'ArrowUp') {
                evento.preventDefault();
                girar(-1);
            } else if (evento.key === 'ArrowRight' || evento.key === 'ArrowDown') {
                evento.preventDefault();
                girar(1);
            }
        });
        // Un clic en la escena gira el camión hacia ese punto (por el camino más corto).
        escena.addEventListener('click', (evento) => {
            if (!reto) {
                return;
            }
            const caja = escena.getBoundingClientRect();
            const x = evento.clientX - caja.left - caja.width / 2;
            const y = evento.clientY - caja.top - caja.height / 2;
            if (Math.hypot(x, y) < caja.width * 0.12) {
                return;
            }
            const grados = (Math.atan2(x, -y) * 180 / Math.PI + 360) % 360;
            const destino = Math.round(grados / (360 / reto.posiciones)) % reto.posiciones;
            let pasos = destino - posicion;
            if (pasos > reto.posiciones / 2) {
                pasos -= reto.posiciones;
            } else if (pasos < -reto.posiciones / 2) {
                pasos += reto.posiciones;
            }
            girar(pasos);
        });

        return {
            cargar,
            respuesta: () => reto ? {idReto: reto.idReto, posicion} : null,
            error: (mensaje) => {
                mostrarError(mensaje);
                if (mensaje) {
                    escena.focus();
                }
            }
        };
    }

    return {crear};
})();
