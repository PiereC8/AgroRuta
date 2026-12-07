/* Asistente (Inicio y Reportes): arma el cuadro, manda la pregunta y muestra la respuesta y los datos que usó (todo
   con textContent, nunca como HTML). Las preguntas de ejemplo cambian según el rol; quién ve qué lo decide el
   servidor, no esta página. */
(function () {
    const caja = document.getElementById('asistente');
    if (!caja) {
        return;
    }
    const dueno = (window.Api.usuario() || {}).rolUsuario === 'DUENO';
    const EJEMPLOS = dueno
        ? ['¿Cuánto me deben y quién?', '¿Cómo me fue este mes frente al mes pasado?',
            '¿Qué producto me deja más ganancia este año?']
        : ['¿Cuántas entregas hubo este mes?', '¿Qué producto tuvo más merma este mes?',
            '¿A qué destino se envió más este año?'];

    function nodo(etiqueta, clase, texto) {
        const n = document.createElement(etiqueta);
        if (clase) {
            n.className = clase;
        }
        if (texto) {
            n.textContent = texto;
        }
        return n;
    }

    const titulo = nodo('h2', null, 'Pregúntale al asistente');
    titulo.id = 'asistente-titulo';
    const explicacion = nodo('p', 'suave', dueno
        ? 'Responde con los números de tu negocio (este mes, el mes pasado, este año y lo que te deben) y dice de dónde sale cada cifra. Solo atiende preguntas del negocio.'
        : 'Responde sobre la operación del negocio (entregas, kilos, merma, productos y destinos). Solo atiende preguntas del negocio.');
    const form = nodo('form', 'asistente__form');
    form.noValidate = true;
    const etiqueta = nodo('label', 'solo-lectores', 'Tu pregunta');
    etiqueta.htmlFor = 'asistente-pregunta';
    const entrada = nodo('input', 'campo__entrada');
    entrada.id = 'asistente-pregunta';
    entrada.type = 'text';
    entrada.maxLength = 300;
    entrada.autocomplete = 'off';
    entrada.placeholder = 'Por ejemplo: ' + EJEMPLOS[0].toLowerCase();
    const boton = nodo('button', 'boton', 'Preguntar');
    boton.type = 'submit';
    form.append(etiqueta, entrada, boton);

    const ejemplos = nodo('div', 'asistente__ejemplos');
    ejemplos.setAttribute('role', 'group');
    ejemplos.setAttribute('aria-label', 'Preguntas de ejemplo');
    for (const ejemplo of EJEMPLOS) {
        const b = nodo('button', 'boton boton-secundario', ejemplo);
        b.type = 'button';
        ejemplos.appendChild(b);
    }

    const resultado = nodo('div', 'asistente__respuesta oculto');
    resultado.setAttribute('aria-live', 'polite');
    const texto = nodo('p');
    const nota = nodo('p', 'suave');
    const detalle = nodo('details');
    const datos = nodo('pre', 'asistente__datos');
    detalle.append(nodo('summary', null, 'Ver los datos que usó'), datos);
    resultado.append(texto, nota, detalle);
    caja.append(titulo, explicacion, form, ejemplos, resultado);

    async function preguntar(pregunta) {
        pregunta = pregunta.trim();
        if (!pregunta) {
            entrada.focus();
            return;
        }
        boton.disabled = true;
        boton.textContent = 'Pensando…';
        resultado.classList.remove('oculto');
        resultado.classList.remove('asistente__respuesta--fuera');
        texto.textContent = 'Revisando los datos del negocio…';
        nota.textContent = '';
        datos.textContent = '';
        detalle.classList.add('oculto');
        try {
            const r = await window.Api.pedir('/api/asistente', {metodo: 'POST', cuerpo: {pregunta}});
            texto.textContent = r.respuesta;
            resultado.classList.toggle('asistente__respuesta--fuera', r.fueraDeAlcance);
            if (!r.fueraDeAlcance) {
                datos.textContent = r.datosUsados;
                detalle.classList.remove('oculto');
            }
            nota.textContent = (r.simulado ? 'Respuesta de prueba: la IA real aún no está activada. ' : '')
                + 'Te quedan ' + r.preguntasRestantes + ' preguntas en 24 horas.'
                + (r.fueraDeAlcance ? '' : ' Comprueba las cifras con los datos que usó.');
        } catch (e) {
            texto.textContent = e.message;
        } finally {
            boton.disabled = false;
            boton.textContent = 'Preguntar';
        }
    }

    form.addEventListener('submit', (e) => {
        e.preventDefault();
        preguntar(entrada.value);
    });
    ejemplos.addEventListener('click', (e) => {
        if (e.target instanceof HTMLButtonElement && !boton.disabled) {
            entrada.value = e.target.textContent;
            preguntar(entrada.value);
        }
    });
})();
