package pe.agroruta.infrastructure.adapter.out.seguridad;

import java.net.URI;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.webauthn4j.WebAuthnManager;
import com.webauthn4j.converter.AttestedCredentialDataConverter;
import com.webauthn4j.converter.exception.DataConversionException;
import com.webauthn4j.converter.util.ObjectConverter;
import com.webauthn4j.credential.CredentialRecord;
import com.webauthn4j.credential.CredentialRecordImpl;
import com.webauthn4j.data.AuthenticationData;
import com.webauthn4j.data.AuthenticationParameters;
import com.webauthn4j.data.AuthenticationRequest;
import com.webauthn4j.data.PublicKeyCredentialParameters;
import com.webauthn4j.data.PublicKeyCredentialType;
import com.webauthn4j.data.RegistrationData;
import com.webauthn4j.data.RegistrationParameters;
import com.webauthn4j.data.RegistrationRequest;
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData;
import com.webauthn4j.data.attestation.authenticator.AuthenticatorData;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.attestation.statement.NoneAttestationStatement;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.server.ServerProperty;
import com.webauthn4j.verifier.exception.VerificationException;

import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.model.HuellaNoValidaException;
import pe.agroruta.domain.port.out.VerificadorHuellaPort;

/**
 * Revisa las respuestas WebAuthn con webauthn4j. Exige que el equipo haya comprobado a la persona (huella, rostro o
 * PIN de Windows Hello) y acepta llaves ES256 y RS256, las que usan Windows Hello y los celulares. No pide
 * certificado del fabricante («attestation none»): basta con que la firma sea de la llave registrada.
 */
public class VerificadorHuellaWebauthn4j implements VerificadorHuellaPort {

    private static final Base64.Encoder CODIFICAR = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODIFICAR = Base64.getUrlDecoder();
    private static final List<PublicKeyCredentialParameters> ALGORITMOS = List.of(
            new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.ES256),
            new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.RS256));

    private final WebAuthnManager webAuthn = WebAuthnManager.createNonStrictWebAuthnManager();
    private final AttestedCredentialDataConverter convertidor =
            new AttestedCredentialDataConverter(new ObjectConverter());
    private final SecureRandom azar = new SecureRandom();
    private final String dominio;
    private final Set<Origin> origenes;

    /**
     * @param origenes direcciones desde donde se abren las páginas (por ejemplo {@code https://agroruta.vercel.app});
     *                 el dominio de las huellas es el de la primera
     */
    public VerificadorHuellaWebauthn4j(List<String> origenes) {
        if (origenes.isEmpty()) {
            throw new IllegalArgumentException("Falta al menos un origen para la huella");
        }
        this.dominio = URI.create(origenes.get(0)).getHost();
        this.origenes = origenes.stream().map(Origin::new).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public String dominio() {
        return dominio;
    }

    @Override
    public String nuevoDesafio() {
        byte[] bytes = new byte[32];
        azar.nextBytes(bytes);
        return CODIFICAR.encodeToString(bytes);
    }

    @Override
    public LlaveRegistrada verificarRegistro(String desafio, RespuestaRegistro respuesta) {
        try {
            RegistrationData datos = webAuthn.verify(
                    new RegistrationRequest(bytes(respuesta.objetoAtestacion()), bytes(respuesta.datosCliente())),
                    new RegistrationParameters(servidor(desafio), ALGORITMOS, true, true));
            AuthenticatorData<?> autenticador = datos.getAttestationObject().getAuthenticatorData();
            AttestedCredentialData llave = autenticador.getAttestedCredentialData();
            return new LlaveRegistrada(CODIFICAR.encodeToString(llave.getCredentialId()),
                    CODIFICAR.encodeToString(convertidor.convert(llave)), autenticador.getSignCount());
        } catch (DataConversionException | VerificationException | IllegalArgumentException e) {
            throw new HuellaNoValidaException();
        }
    }

    @Override
    public long verificarEntrada(String desafio, CredencialHuella credencial, RespuestaEntrada respuesta) {
        try {
            AttestedCredentialData llave = convertidor.convert(bytes(credencial.llavePublica()));
            CredentialRecord registro = new CredentialRecordImpl(new NoneAttestationStatement(), null, null, null,
                    credencial.contadorFirmas(), llave, null, null, null, null);
            AuthenticationData datos = webAuthn.verify(
                    new AuthenticationRequest(bytes(respuesta.idCredencial()), bytes(respuesta.datosAutenticador()),
                            bytes(respuesta.datosCliente()), bytes(respuesta.firma())),
                    new AuthenticationParameters(servidor(desafio), registro, List.of(llave.getCredentialId()),
                            true, true));
            return datos.getAuthenticatorData().getSignCount();
        } catch (DataConversionException | VerificationException | IllegalArgumentException e) {
            throw new HuellaNoValidaException();
        }
    }

    private ServerProperty servidor(String desafio) {
        return new ServerProperty(origenes, dominio, new DefaultChallenge(bytes(desafio)));
    }

    private static byte[] bytes(String base64url) {
        if (base64url == null) {
            throw new IllegalArgumentException("Falta un dato de la huella");
        }
        return DECODIFICAR.decode(base64url);
    }
}
