package pe.agroruta.infrastructure.adapter.out.seguridad;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.dataformat.cbor.databind.CBORMapper;
import com.webauthn4j.converter.util.ObjectConverter;
import com.webauthn4j.data.attestation.authenticator.EC2COSEKey;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;

import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaEntrada;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaRegistro;

/**
 * Hace lo mismo que Windows Hello, pero en la prueba: crea una llave ES256 y firma los desafíos con ella, con los
 * mismos bytes que manda el navegador (WebAuthn nivel 2, atestación «none»).
 */
final class AutenticadorDePrueba {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final byte PRESENTE = 0x01;
    private static final byte VERIFICADO = 0x04;
    private static final byte CON_LLAVE = 0x40;

    private final KeyPair llaves;
    private final byte[] idCredencial = new byte[16];
    private final String dominio;
    private final String origen;
    long contador;

    AutenticadorDePrueba(String dominio, String origen) {
        this.dominio = dominio;
        this.origen = origen;
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("EC");
            generador.initialize(new ECGenParameterSpec("secp256r1"));
            llaves = generador.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
        new java.security.SecureRandom().nextBytes(idCredencial);
    }

    String idCredencial() {
        return B64.encodeToString(idCredencial);
    }

    RespuestaRegistro registrar(String desafio) {
        return registrar(desafio, origen, (byte) (PRESENTE | VERIFICADO));
    }

    RespuestaRegistro registrar(String desafio, String origenUsado, byte banderas) {
        byte[] llavePublica = new ObjectConverter().getCborConverter().writeValueAsBytes(
                EC2COSEKey.create((ECPublicKey) llaves.getPublic(), COSEAlgorithmIdentifier.ES256));
        ByteArrayOutputStream datos = new ByteArrayOutputStream();
        datos.writeBytes(cabecera((byte) (banderas | CON_LLAVE)));
        datos.writeBytes(new byte[16]);
        datos.writeBytes(ByteBuffer.allocate(2).putShort((short) idCredencial.length).array());
        datos.writeBytes(idCredencial);
        datos.writeBytes(llavePublica);

        Map<String, Object> atestacion = new LinkedHashMap<>();
        atestacion.put("fmt", "none");
        atestacion.put("attStmt", Map.of());
        atestacion.put("authData", datos.toByteArray());
        try {
            byte[] objeto = new CBORMapper().writeValueAsBytes(atestacion);
            return new RespuestaRegistro(B64.encodeToString(objeto),
                    B64.encodeToString(cliente("webauthn.create", desafio, origenUsado)));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    RespuestaEntrada firmar(String desafio) {
        return firmar(desafio, origen);
    }

    RespuestaEntrada firmar(String desafio, String origenUsado) {
        contador++;
        byte[] datos = cabecera((byte) (PRESENTE | VERIFICADO));
        byte[] cliente = cliente("webauthn.get", desafio, origenUsado);
        try {
            Signature firma = Signature.getInstance("SHA256withECDSA");
            firma.initSign(llaves.getPrivate());
            firma.update(datos);
            firma.update(MessageDigest.getInstance("SHA-256").digest(cliente));
            return new RespuestaEntrada(idCredencial(), B64.encodeToString(datos), B64.encodeToString(cliente),
                    B64.encodeToString(firma.sign()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private byte[] cabecera(byte banderas) {
        try {
            byte[] hashDominio = MessageDigest.getInstance("SHA-256").digest(dominio.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(37).put(hashDominio).put(banderas).putInt((int) contador).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] cliente(String tipo, String desafio, String origen) {
        return ("{\"type\":\"" + tipo + "\",\"challenge\":\"" + desafio + "\",\"origin\":\"" + origen
                + "\",\"crossOrigin\":false}").getBytes(StandardCharsets.UTF_8);
    }
}
