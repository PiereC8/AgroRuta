'use strict';

/**
 * Huella digital con WebAuthn (Windows Hello en la laptop o el lector del celular). La huella nunca sale del
 * equipo: el navegador solo entrega una firma, que el servidor revisa con la llave pública registrada.
 */
window.Huella = (function () {

    const aBytes = (texto) => {
        const base64 = texto.replace(/-/g, '+').replace(/_/g, '/');
        const relleno = base64 + '='.repeat((4 - base64.length % 4) % 4);
        return Uint8Array.from(atob(relleno), (c) => c.charCodeAt(0));
    };

    const aTexto = (bytes) => {
        let binario = '';
        for (const b of new Uint8Array(bytes)) {
            binario += String.fromCharCode(b);
        }
        return btoa(binario).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
    };

    /** ¿Este equipo tiene lector de huella, rostro o PIN de Windows Hello? */
    async function disponible() {
        if (!window.PublicKeyCredential || !navigator.credentials
            || !PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable) {
            return false;
        }
        try {
            return await PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable();
        } catch {
            return false;
        }
    }

    /** Explica en palabras simples por qué no se pudo usar la huella. */
    function mensaje(error) {
        if (error && error.name === 'NotAllowedError') {
            return 'Se canceló o pasó el tiempo sin poner el dedo. Vuelve a intentarlo.';
        }
        if (error && error.name === 'InvalidStateError') {
            return 'Esta persona ya tiene su huella registrada en este equipo.';
        }
        if (error && error.name === 'SecurityError') {
            return 'La huella solo funciona en la dirección oficial del sistema (con https).';
        }
        return (error && error.message) || 'No se pudo usar la huella en este equipo.';
    }

    /** Pide a Windows Hello que cree la llave de la persona en este equipo. */
    async function registrar(opciones) {
        try {
            const credencial = await navigator.credentials.create({
                publicKey: {
                    challenge: aBytes(opciones.desafio),
                    rp: {id: opciones.dominio, name: 'AgroRuta'},
                    user: {id: aBytes(opciones.idUsuarioHuella), name: opciones.nombreUsuario,
                        displayName: opciones.nombreUsuario},
                    pubKeyCredParams: [{type: 'public-key', alg: -7}, {type: 'public-key', alg: -257}],
                    authenticatorSelection: {authenticatorAttachment: 'platform', userVerification: 'required',
                        residentKey: 'discouraged'},
                    excludeCredentials: (opciones.excluir || []).map((id) => ({type: 'public-key', id: aBytes(id)})),
                    attestation: 'none',
                    timeout: 120000
                }
            });
            return {
                objetoAtestacion: aTexto(credencial.response.attestationObject),
                datosCliente: aTexto(credencial.response.clientDataJSON)
            };
        } catch (error) {
            throw new Error(mensaje(error));
        }
    }

    /** Pide a Windows Hello que firme el desafío con la llave de la persona. */
    async function firmar(opciones) {
        try {
            const credencial = await navigator.credentials.get({
                publicKey: {
                    challenge: aBytes(opciones.desafio),
                    rpId: opciones.dominio,
                    allowCredentials: opciones.permitidas.map((id) => ({type: 'public-key', id: aBytes(id)})),
                    userVerification: 'required',
                    timeout: 120000
                }
            });
            return {
                idCredencial: aTexto(credencial.rawId),
                datosAutenticador: aTexto(credencial.response.authenticatorData),
                datosCliente: aTexto(credencial.response.clientDataJSON),
                firma: aTexto(credencial.response.signature)
            };
        } catch (error) {
            throw new Error(mensaje(error));
        }
    }

    /** Nombre sugerido para reconocer el equipo en la lista. */
    function nombreSugerido() {
        const datos = navigator.userAgent;
        const sistema = /Windows/.test(datos) ? 'Windows' : /Android/.test(datos) ? 'Android'
            : /iPhone|iPad/.test(datos) ? 'iPhone' : /Mac/.test(datos) ? 'Mac' : 'Equipo';
        return (/Android|iPhone/.test(datos) ? 'Celular ' : 'Laptop ') + sistema;
    }

    return {disponible, registrar, firmar, nombreSugerido};
})();
