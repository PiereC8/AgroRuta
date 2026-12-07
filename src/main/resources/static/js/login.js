'use strict';

(function () {
    const $ = (id) => document.getElementById(id);

    const CAMPOS = [
        {id: 'negocio', vacio: 'Escribe el código de tu negocio.'},
        {id: 'usuario', vacio: 'Escribe tu usuario.'},
        {id: 'clave', vacio: 'Escribe tu contraseña.'}
    ];

    if (window.Api.haySesion()) {
        window.location.replace('/inicio.html');
        return;
    }

    // RFF-01 (sesión única): se llegó aquí porque el servidor dio la sesión por terminada.
    if (new URLSearchParams(window.location.search).get('sesion') === 'vencida') {
        const aviso = document.getElementById('aviso');
        aviso.textContent = 'Tu sesión terminó (por 5 minutos sin actividad o porque se cerró). Entra otra vez.';
        aviso.classList.remove('oculto', 'aviso--error');
        aviso.classList.add('aviso--atencion');
    }

    // ---------- Despertar el servidor ----------
    // Render duerme el servidor tras 15 minutos sin uso y tarda hasta un minuto en despertar; Vercel no espera tanto.
    // Si el inicio de sesión salía en ese momento, Vercel cortaba (error en pantalla) pero el servidor lo recibía igual
    // y mandaba un código; al volver a pulsar «Entrar» llegaba un segundo código. Por eso primero se despierta el
    // servidor (empieza apenas se abre la página) y solo cuando responde se mandan el usuario y la clave.
    const ESPERA_MAXIMA_MS = 180000;
    let despertando = null;

    function despertar() {
        if (!despertando) {
            despertando = (async () => {
                const limite = Date.now() + ESPERA_MAXIMA_MS;
                while (Date.now() < limite) {
                    try {
                        const r = await fetch('/api/publico/despierto', {cache: 'no-store'});
                        if (r.ok) {
                            return true;
                        }
                    } catch (e) {
                        // Sin respuesta todavía: se vuelve a intentar.
                    }
                    await new Promise((listo) => setTimeout(listo, 4000));
                }
                return false;
            })().then((listo) => {
                if (!listo) {
                    despertando = null;
                }
                return listo;
            });
        }
        return despertando;
    }

    /** Espera a que el servidor responda; si tarda, lo dice en pantalla con los segundos que van. */
    async function esperarServidor() {
        const pronto = await Promise.race([despertar(), new Promise((r) => setTimeout(() => r(null), 1200))]);
        if (pronto !== null) {
            return pronto;
        }
        const inicio = Date.now();
        const aviso = $('aviso');
        const pintar = () => {
            aviso.textContent = 'Despertando el servidor… ' + Math.round((Date.now() - inicio) / 1000) + ' s. '
                + 'Si nadie lo usó en un rato tarda hasta un minuto. No cierres la página: entrarás solo.';
        };
        aviso.classList.remove('oculto', 'aviso--error');
        aviso.classList.add('aviso--atencion');
        pintar();
        $('entrar').textContent = 'Despertando el servidor…';
        const reloj = setInterval(pintar, 1000);
        try {
            return await despertar();
        } finally {
            clearInterval(reloj);
            ocultarAviso();
            $('entrar').textContent = 'Entrando…';
        }
    }

    // ---------- Captcha «Gira el camión» ----------
    // Se carga cuando el servidor ya respondió. Cada reto sirve para un solo intento: después de cada «Entrar»
    // (salga bien o mal) se pide otro.
    const captcha = window.Captcha.crear($('captcha'));
    const MENSAJE_CAPTCHA = 'El camión no apunta';

    despertar().then((listo) => {
        if (listo) {
            captcha.cargar();
        }
    });

    function marcarError(campo, mensaje) {
        const caja = $('campo-' + campo.id);
        const entrada = $(campo.id);
        const texto = $(campo.id + '-error');
        caja.classList.toggle('campo--error', Boolean(mensaje));
        entrada.setAttribute('aria-invalid', mensaje ? 'true' : 'false');
        texto.textContent = mensaje || '';
        texto.classList.toggle('oculto', !mensaje);
    }

    function revisar(campo) {
        const valor = $(campo.id).value.trim();
        marcarError(campo, valor ? null : campo.vacio);
        return Boolean(valor);
    }

    function mostrarAviso(texto) {
        const aviso = $('aviso');
        aviso.textContent = texto;
        aviso.classList.remove('oculto', 'aviso--atencion');
        aviso.classList.add('aviso--error');
        aviso.focus();
    }

    function ocultarAviso() {
        $('aviso').classList.add('oculto');
    }

    function ocupado(si) {
        const boton = $('entrar');
        boton.disabled = si;
        boton.textContent = si ? 'Entrando…' : 'Entrar';
    }

    async function entrar(evento) {
        evento.preventDefault();
        ocultarAviso();
        const fallos = CAMPOS.filter((campo) => !revisar(campo));
        if (fallos.length > 0) {
            $(fallos[0].id).focus();
            return;
        }
        ocupado(true);
        let recargarCaptcha = false;
        try {
            if (!await esperarServidor()) {
                mostrarAviso('El servidor no respondió en 3 minutos. Revisa tu internet e inténtalo de nuevo.');
                return;
            }
            const reto = captcha.respuesta();
            if (!reto) {
                await captcha.cargar();
                captcha.error('Gira el camión hasta que apunte a la bandera y vuelve a pulsar «Entrar».');
                return;
            }
            recargarCaptcha = true;
            const respuesta = await window.Api.pedir('/api/auth/login', {
                metodo: 'POST',
                sinRedireccion: true,
                cuerpo: {
                    identificadorNegocio: $('negocio').value.trim(),
                    nombreUsuario: $('usuario').value.trim(),
                    clave: $('clave').value,
                    idReto: reto.idReto,
                    posicion: reto.posicion
                }
            });
            if (respuesta.rolUsuario !== 'DUENO' && respuesta.rolUsuario !== 'OPERADOR') {
                mostrarAviso('Esta pantalla es para el Dueño y el Operador de un negocio.');
                return;
            }
            if (respuesta.requiereCodigo) {
                pedirCodigo(respuesta);
                return;
            }
            entrarConSesion(respuesta);
        } catch (error) {
            if (error.estado === 400 && error.message.startsWith(MENSAJE_CAPTCHA)) {
                await captcha.cargar();
                recargarCaptcha = false;
                captcha.error(error.message);
                return;
            }
            // Nunca se dice cuál de los datos falló: así no se ayuda a adivinar usuarios.
            mostrarAviso(error.estado === 401
                ? 'El negocio, el usuario o la contraseña no son correctos. Después de 5 intentos fallidos la cuenta '
                    + 'se bloquea 15 minutos.'
                : error.message);
        } finally {
            ocupado(false);
            if (recargarCaptcha) {
                captcha.cargar();
            }
        }
    }

    // ---------- Entrar con huella ----------
    // Pide el negocio y el usuario (no la contraseña); Windows Hello pide el dedo y firma el desafío del servidor.
    async function entrarConHuella() {
        ocultarAviso();
        const fallos = CAMPOS.filter((campo) => campo.id !== 'clave' && !revisar(campo));
        marcarError(CAMPOS[2], null);
        if (fallos.length > 0) {
            $(fallos[0].id).focus();
            return;
        }
        const boton = $('entrar-huella');
        boton.disabled = true;
        boton.textContent = 'Esperando tu huella…';
        try {
            if (!await esperarServidor()) {
                mostrarAviso('El servidor no respondió en 3 minutos. Revisa tu internet e inténtalo de nuevo.');
                return;
            }
            const identificadorNegocio = $('negocio').value.trim();
            const opciones = await window.Api.pedir('/api/auth/huella/opciones', {
                metodo: 'POST', sinRedireccion: true,
                cuerpo: {identificadorNegocio, nombreUsuario: $('usuario').value.trim()}
            });
            const firma = await window.Huella.firmar(opciones);
            const respuesta = await window.Api.pedir('/api/auth/huella', {
                metodo: 'POST', sinRedireccion: true,
                cuerpo: {identificadorNegocio, idDesafio: opciones.idDesafio, ...firma}
            });
            entrarConSesion(respuesta);
        } catch (error) {
            mostrarAviso(error.message);
        } finally {
            boton.disabled = false;
            boton.textContent = 'Entrar con huella';
            $('entrar').textContent = 'Entrar';
        }
    }

    window.Huella.disponible().then((si) => {
        $('entrar-huella').classList.toggle('oculto', !si);
    });
    $('entrar-huella').addEventListener('click', entrarConHuella);

    function entrarConSesion(respuesta) {
        window.Api.guardarSesion(respuesta.token, {
            nombreUsuario: $('usuario').value.trim(),
            rolUsuario: respuesta.rolUsuario,
            identificadorNegocio: respuesta.identificadorNegocio
        });
        // Dueño sin correo: entra, y en Inicio se le pide registrarlo para activar la verificación en dos pasos.
        try {
            if (respuesta.avisoCorreo) {
                sessionStorage.setItem('agroruta.avisoCorreo', '1');
            } else {
                sessionStorage.removeItem('agroruta.avisoCorreo');
            }
        } catch (e) {
            // Sin almacenamiento solo se pierde el aviso.
        }
        window.location.replace('/inicio.html');
    }

    // ---------- Verificación en dos pasos (RFF-01, solo el Dueño) ----------
    // El servidor no da el token hasta recibir el código de 6 dígitos que le llegó al Dueño a su correo.

    let desafio = null;
    let negocioDelCodigo = null;
    let temporizador = null;

    function errorCodigo(mensaje) {
        $('campo-codigo').classList.toggle('campo--error', Boolean(mensaje));
        $('codigo').setAttribute('aria-invalid', mensaje ? 'true' : 'false');
        $('codigo-error').textContent = mensaje || '';
        $('codigo-error').classList.toggle('oculto', !mensaje);
    }

    // «Enviar otro código» se habilita a los 60 segundos, como pide el servidor.
    function esperarParaReenviar(segundos) {
        clearInterval(temporizador);
        let quedan = segundos;
        const boton = $('reenviar');
        const pintar = () => {
            boton.disabled = quedan > 0;
            boton.textContent = quedan > 0 ? 'Enviar otro código (' + quedan + ' s)' : 'Enviar otro código';
        };
        pintar();
        temporizador = setInterval(() => {
            quedan -= 1;
            pintar();
            if (quedan <= 0) {
                clearInterval(temporizador);
            }
        }, 1000);
    }

    function mostrarPaso(codigo) {
        $('formulario').classList.toggle('oculto', codigo);
        $('enlace-recuperar').classList.toggle('oculto', codigo);
        $('formulario-codigo').classList.toggle('oculto', !codigo);
    }

    function pedirCodigo(respuesta) {
        desafio = respuesta.desafio;
        negocioDelCodigo = respuesta.identificadorNegocio;
        $('codigo-texto').textContent = 'Por tu seguridad, te enviamos un código de 6 dígitos a '
            + respuesta.correoOculto + '. Escríbelo para entrar.';
        $('codigo').value = '';
        errorCodigo(null);
        mostrarPaso(true);
        esperarParaReenviar(60);
        $('codigo').focus();
    }

    async function verificar(evento) {
        evento.preventDefault();
        ocultarAviso();
        const codigo = $('codigo').value.replace(/\D/g, '');
        if (codigo.length !== 6) {
            errorCodigo('Escribe los 6 dígitos del código.');
            $('codigo').focus();
            return;
        }
        errorCodigo(null);
        const boton = $('verificar');
        boton.disabled = true;
        boton.textContent = 'Verificando…';
        try {
            const respuesta = await window.Api.pedir('/api/auth/verificar', {
                metodo: 'POST',
                sinRedireccion: true,
                cuerpo: {identificadorNegocio: negocioDelCodigo, desafio, codigo}
            });
            clearInterval(temporizador);
            entrarConSesion(respuesta);
        } catch (error) {
            errorCodigo(error.message);
            $('codigo').select();
        } finally {
            boton.disabled = false;
            boton.textContent = 'Verificar y entrar';
        }
    }

    async function reenviar() {
        ocultarAviso();
        $('reenviar').disabled = true;
        try {
            const respuesta = await window.Api.pedir('/api/auth/reenviar-codigo', {
                metodo: 'POST',
                sinRedireccion: true,
                cuerpo: {identificadorNegocio: negocioDelCodigo, desafio}
            });
            errorCodigo(null);
            $('codigo-texto').textContent = respuesta.mensaje + ' Escríbelo para entrar.';
            $('codigo').value = '';
            $('codigo').focus();
            esperarParaReenviar(60);
        } catch (error) {
            errorCodigo(error.message);
            $('reenviar').disabled = false;
        }
    }

    function volver() {
        clearInterval(temporizador);
        desafio = null;
        $('clave').value = '';
        mostrarPaso(false);
        $('clave').focus();
    }

    $('formulario-codigo').addEventListener('submit', verificar);
    $('reenviar').addEventListener('click', reenviar);
    $('volver').addEventListener('click', volver);
    // Si se pega el código del correo, se envía solo al tener los 6 dígitos.
    $('codigo').addEventListener('input', () => {
        if ($('codigo').value.replace(/\D/g, '').length === 6 && !$('verificar').disabled) {
            $('formulario-codigo').requestSubmit();
        }
    });

    for (const campo of CAMPOS) {
        $(campo.id).addEventListener('blur', () => {
            if ($(campo.id).value.trim() || $('campo-' + campo.id).classList.contains('campo--error')) {
                revisar(campo);
            }
        });
        $(campo.id).addEventListener('input', () => {
            if ($('campo-' + campo.id).classList.contains('campo--error')) {
                revisar(campo);
            }
        });
    }

    $('ver-clave').addEventListener('click', () => {
        const visible = $('clave').type === 'text';
        $('clave').type = visible ? 'password' : 'text';
        $('ver-clave').textContent = visible ? 'Mostrar' : 'Ocultar';
        $('ver-clave').setAttribute('aria-pressed', visible ? 'false' : 'true');
    });
    $('formulario').addEventListener('submit', entrar);
})();
