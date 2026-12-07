// ACCESIBILIDAD: engranaje en todas las páginas con cuatro opciones que se activan solo si hacen falta:
// texto grande, alto contraste, colores para daltónicos y lectura en voz alta. Se guardan en este navegador
// (localStorage) y valen para todas las páginas, también las del conductor y del comprador.
// Se carga en el <head> para poner las clases antes de pintar (sin parpadeo); el botón se arma al cargar la página.
'use strict';

window.Accesibilidad = (function () {
    const CLAVE = 'agroruta.accesibilidad';
    const OPCIONES = [
        {id: 'texto', clase: 'a11y-texto-grande', titulo: 'Texto grande', ayuda: 'Agranda las letras y los botones.'},
        {id: 'contraste', clase: 'a11y-contraste', titulo: 'Alto contraste',
            ayuda: 'Negro sobre blanco y bordes marcados.'},
        {id: 'daltonicos', clase: 'a11y-daltonicos', titulo: 'Colores para daltónicos',
            ayuda: 'Cambia verde y rojo por azul y naranja.'},
        {id: 'voz', clase: 'a11y-voz', titulo: 'Leer en voz alta',
            ayuda: 'Lee los avisos al aparecer y agrega «Leer esta página».'}
    ];
    const raiz = document.documentElement;

    function leer() {
        try {
            return JSON.parse(localStorage.getItem(CLAVE)) || {};
        } catch (e) {
            return {};
        }
    }

    function guardar(valores) {
        try {
            localStorage.setItem(CLAVE, JSON.stringify(valores));
        } catch (e) {
            // Sin almacenamiento (modo privado estricto): vale solo para esta página.
        }
    }

    function aplicar(valores) {
        for (const o of OPCIONES) {
            raiz.classList.toggle(o.clase, Boolean(valores[o.id]));
        }
    }

    aplicar(leer());

    // ---- Voz (la del propio navegador; no sale nada a internet desde AgroRuta) ----

    const hayVoz = 'speechSynthesis' in window && 'SpeechSynthesisUtterance' in window;

    function vozEnEspanol() {
        const voces = window.speechSynthesis.getVoices();
        return voces.find((v) => /^es[-_]PE/i.test(v.lang)) || voces.find((v) => /^es[-_](419|MX|US|CO|AR|CL)/i.test(v.lang))
            || voces.find((v) => /^es/i.test(v.lang)) || null;
    }

    function decir(texto) {
        if (!hayVoz || !texto || !texto.trim()) {
            return;
        }
        window.speechSynthesis.cancel();
        const frase = new SpeechSynthesisUtterance(texto.replace(/\s+/g, ' ').trim().slice(0, 4000));
        frase.lang = 'es-PE';
        const voz = vozEnEspanol();
        if (voz) {
            frase.voice = voz;
        }
        frase.rate = 0.95;
        window.speechSynthesis.speak(frase);
    }

    function callar() {
        if (hayVoz) {
            window.speechSynthesis.cancel();
        }
    }

    /** Lo seleccionado, o la ventana abierta, o el contenido principal de la página. */
    function textoParaLeer() {
        const seleccion = String(window.getSelection ? window.getSelection() : '').trim();
        if (seleccion) {
            return seleccion;
        }
        const ventana = document.querySelector('[role="dialog"]:not(.oculto)');
        const zona = ventana || document.querySelector('main') || document.body;
        const copia = zona.cloneNode(true);
        copia.querySelectorAll('script, style, svg, .a11y, [aria-hidden="true"], .oculto').forEach((n) => n.remove());
        return copia.innerText || copia.textContent || '';
    }

    // Avisos breves (los «toast») y mensajes que la página anuncia: se leen solos con la voz activada.
    function vigilarAvisos() {
        const observador = new MutationObserver((cambios) => {
            if (!leer().voz) {
                return;
            }
            for (const c of cambios) {
                for (const n of c.addedNodes) {
                    if (n.nodeType === 1 && n.classList.contains('toast')) {
                        decir((n.querySelector('.toast__texto') || n).textContent);
                    }
                }
            }
        });
        observador.observe(document.body, {childList: true, subtree: true});
    }

    // ---- Engranaje ----

    function el(etiqueta, clase, texto) {
        const e = document.createElement(etiqueta);
        if (clase) {
            e.className = clase;
        }
        if (texto !== undefined) {
            e.textContent = texto;
        }
        return e;
    }

    function engranaje() {
        const NS = 'http://www.w3.org/2000/svg';
        const svg = document.createElementNS(NS, 'svg');
        svg.setAttribute('viewBox', '0 0 24 24');
        svg.setAttribute('aria-hidden', 'true');
        for (const d of ['M12 15.5a3.5 3.5 0 100-7 3.5 3.5 0 000 7z',
            'M19.4 15a1.7 1.7 0 00.3 1.8l.1.1a2 2 0 11-2.8 2.8l-.1-.1a1.7 1.7 0 00-1.8-.3 1.7 1.7 0 00-1 1.5V21a2 2 0 '
            + '01-4 0v-.1a1.7 1.7 0 00-1.1-1.5 1.7 1.7 0 00-1.8.3l-.1.1a2 2 0 11-2.8-2.8l.1-.1a1.7 1.7 0 00.3-1.8 1.7 '
            + '1.7 0 00-1.5-1H3a2 2 0 010-4h.1a1.7 1.7 0 001.5-1.1 1.7 1.7 0 00-.3-1.8l-.1-.1a2 2 0 112.8-2.8l.1.1a1.7 '
            + '1.7 0 001.8.3H9a1.7 1.7 0 001-1.5V3a2 2 0 014 0v.1a1.7 1.7 0 001 1.5 1.7 1.7 0 001.8-.3l.1-.1a2 2 0 112.8 '
            + '2.8l-.1.1a1.7 1.7 0 00-.3 1.8V9a1.7 1.7 0 001.5 1H21a2 2 0 010 4h-.1a1.7 1.7 0 00-1.5 1z']) {
            const trazo = document.createElementNS(NS, 'path');
            trazo.setAttribute('d', d);
            svg.appendChild(trazo);
        }
        return svg;
    }

    function montar() {
        const caja = el('div', 'a11y');
        const boton = el('button', 'a11y__boton');
        boton.type = 'button';
        boton.setAttribute('aria-label', 'Opciones de accesibilidad');
        boton.setAttribute('aria-expanded', 'false');
        boton.setAttribute('aria-controls', 'a11y-panel');
        boton.title = 'Accesibilidad';
        boton.appendChild(engranaje());

        const panel = el('div', 'a11y__panel oculto');
        panel.id = 'a11y-panel';
        panel.setAttribute('role', 'group');
        panel.setAttribute('aria-label', 'Accesibilidad');
        panel.appendChild(el('p', 'a11y__titulo', 'Accesibilidad'));

        const valores = leer();
        for (const o of OPCIONES) {
            if (o.id === 'voz' && !hayVoz) {
                continue;
            }
            const fila = el('label', 'a11y__opcion');
            const casilla = el('input');
            casilla.type = 'checkbox';
            casilla.setAttribute('role', 'switch');
            casilla.checked = Boolean(valores[o.id]);
            casilla.addEventListener('change', () => {
                const actuales = leer();
                actuales[o.id] = casilla.checked;
                guardar(actuales);
                aplicar(actuales);
                leerPagina.classList.toggle('oculto', !actuales.voz);
                if (o.id === 'voz') {
                    if (casilla.checked) {
                        decir('Lectura en voz alta activada.');
                    } else {
                        callar();
                    }
                }
            });
            const textos = el('span', 'a11y__textos');
            textos.append(el('span', 'a11y__nombre', o.titulo), el('span', 'a11y__ayuda', o.ayuda));
            fila.append(casilla, textos);
            panel.appendChild(fila);
        }

        const leerPagina = el('div', 'a11y__voz' + (valores.voz ? '' : ' oculto'));
        const leerBoton = el('button', 'boton boton-secundario', 'Leer esta página');
        leerBoton.type = 'button';
        leerBoton.addEventListener('click', () => decir(textoParaLeer()));
        const pararBoton = el('button', 'boton boton-secundario', 'Detener');
        pararBoton.type = 'button';
        pararBoton.addEventListener('click', callar);
        leerPagina.append(leerBoton, pararBoton, el('p', 'a11y__ayuda', 'Consejo: selecciona un texto y pulsa «Leer '
            + 'esta página» para escuchar solo eso.'));
        if (hayVoz) {
            panel.appendChild(leerPagina);
        }
        const restablecer = el('button', 'a11y__restablecer', 'Quitar todo');
        restablecer.type = 'button';
        restablecer.addEventListener('click', () => {
            guardar({});
            aplicar({});
            callar();
            panel.querySelectorAll('input[type="checkbox"]').forEach((c) => { c.checked = false; });
            leerPagina.classList.add('oculto');
        });
        panel.appendChild(restablecer);

        function abrir(si) {
            panel.classList.toggle('oculto', !si);
            boton.setAttribute('aria-expanded', si ? 'true' : 'false');
            if (si) {
                const primera = panel.querySelector('input');
                if (primera) {
                    primera.focus();
                }
            }
        }
        boton.addEventListener('click', () => abrir(panel.classList.contains('oculto')));
        document.addEventListener('keydown', (e) => {
            if (e.key === 'Escape' && !panel.classList.contains('oculto')) {
                abrir(false);
                boton.focus();
            }
        });
        document.addEventListener('click', (e) => {
            if (!caja.contains(e.target)) {
                abrir(false);
            }
        });

        caja.append(panel, boton);
        document.body.appendChild(caja);
        if (hayVoz) {
            vigilarAvisos();
            // Algunas computadoras cargan las voces tarde.
            window.speechSynthesis.getVoices();
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', montar);
    } else {
        montar();
    }

    return {decir, callar, vozActiva: () => Boolean(leer().voz) && hayVoz};
})();
