/* Asistente de Reportes: manda la pregunta del Dueño y muestra la respuesta y los datos que usó (todo con
   textContent, nunca como HTML). */
(function () {
    const form = document.getElementById('asistente-form');
    const entrada = document.getElementById('asistente-pregunta');
    const boton = document.getElementById('asistente-enviar');
    const caja = document.getElementById('asistente-respuesta');
    const texto = document.getElementById('asistente-texto');
    const nota = document.getElementById('asistente-nota');
    const datos = document.getElementById('asistente-datos');

    async function preguntar(pregunta) {
        pregunta = pregunta.trim();
        if (!pregunta) {
            entrada.focus();
            return;
        }
        boton.disabled = true;
        boton.textContent = 'Pensando…';
        caja.classList.remove('oculto');
        texto.textContent = 'Revisando tus reportes…';
        nota.textContent = '';
        datos.textContent = '';
        try {
            const r = await window.Api.pedir('/api/reportes/asistente', {metodo: 'POST', cuerpo: {pregunta}});
            texto.textContent = r.respuesta;
            datos.textContent = r.datosUsados;
            nota.textContent = (r.simulado ? 'Respuesta de prueba: la IA real aún no está activada. ' : '')
                + 'Te quedan ' + r.preguntasRestantes + ' preguntas en 24 horas. Comprueba las cifras en tus reportes.';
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
    document.getElementById('asistente-ejemplos').addEventListener('click', (e) => {
        if (e.target instanceof HTMLButtonElement && !boton.disabled) {
            entrada.value = e.target.textContent;
            preguntar(entrada.value);
        }
    });
})();
