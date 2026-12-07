package pe.agroruta.infrastructure.adapter.out.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.model.HuellaNoValidaException;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.LlaveRegistrada;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaEntrada;

/** La verificación real (webauthn4j) con un autenticador de prueba que firma como Windows Hello. */
class VerificadorHuellaWebauthn4jTest {

    private static final String ORIGEN = "https://agroruta.vercel.app";
    private final VerificadorHuellaWebauthn4j verificador =
            new VerificadorHuellaWebauthn4j(List.of(ORIGEN, "http://localhost:8080"));
    private final AutenticadorDePrueba equipo = new AutenticadorDePrueba("agroruta.vercel.app", ORIGEN);

    private CredencialHuella registrada() {
        String desafio = verificador.nuevoDesafio();
        LlaveRegistrada llave = verificador.verificarRegistro(desafio, equipo.registrar(desafio));
        return CredencialHuella.nueva(1L, llave.idCredencial(), llave.llavePublica(), llave.contadorFirmas(),
                "Laptop", Instant.now()).conId(1L);
    }

    @Test
    void el_dominio_sale_del_primer_origen_y_los_desafios_son_al_azar() {
        assertThat(verificador.dominio()).isEqualTo("agroruta.vercel.app");
        String desafio = verificador.nuevoDesafio();
        assertThat(desafio).hasSize(43).isNotEqualTo(verificador.nuevoDesafio());
        assertThatThrownBy(() -> new VerificadorHuellaWebauthn4j(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void registra_la_llave_y_luego_acepta_su_firma() {
        CredencialHuella credencial = registrada();
        assertThat(credencial.idCredencial()).isEqualTo(equipo.idCredencial());
        assertThat(credencial.llavePublica()).isNotBlank();

        String desafio = verificador.nuevoDesafio();
        long contador = verificador.verificarEntrada(desafio, credencial, equipo.firmar(desafio));

        assertThat(contador).isEqualTo(1);
    }

    @Test
    void rechaza_el_registro_con_otro_desafio_otro_sitio_o_sin_comprobar_a_la_persona() {
        String desafio = verificador.nuevoDesafio();
        String otro = verificador.nuevoDesafio();
        assertThatThrownBy(() -> verificador.verificarRegistro(desafio, equipo.registrar(otro)))
                .isInstanceOf(HuellaNoValidaException.class);
        assertThatThrownBy(() -> verificador.verificarRegistro(desafio,
                equipo.registrar(desafio, "https://sitio-falso.pe", (byte) 0x05)))
                .isInstanceOf(HuellaNoValidaException.class);
        // Solo «presente» (tocó una llave) pero sin huella, rostro ni PIN.
        assertThatThrownBy(() -> verificador.verificarRegistro(desafio, equipo.registrar(desafio, ORIGEN, (byte) 0x01)))
                .isInstanceOf(HuellaNoValidaException.class);
    }

    @Test
    void rechaza_firmas_de_otro_desafio_sitio_o_alteradas() {
        CredencialHuella credencial = registrada();
        String desafio = verificador.nuevoDesafio();

        assertThatThrownBy(() -> verificador.verificarEntrada(desafio, credencial,
                equipo.firmar(verificador.nuevoDesafio())))
                .isInstanceOf(HuellaNoValidaException.class);
        assertThatThrownBy(() -> verificador.verificarEntrada(desafio, credencial,
                equipo.firmar(desafio, "https://sitio-falso.pe")))
                .isInstanceOf(HuellaNoValidaException.class);

        RespuestaEntrada buena = equipo.firmar(desafio);
        RespuestaEntrada otraFirma = equipo.firmar(verificador.nuevoDesafio());
        assertThatThrownBy(() -> verificador.verificarEntrada(desafio, credencial, new RespuestaEntrada(
                buena.idCredencial(), buena.datosAutenticador(), buena.datosCliente(), otraFirma.firma())))
                .isInstanceOf(HuellaNoValidaException.class);
        assertThatThrownBy(() -> verificador.verificarEntrada(desafio, credencial, new RespuestaEntrada(
                buena.idCredencial(), "@@no-es-base64@@", buena.datosCliente(), buena.firma())))
                .isInstanceOf(HuellaNoValidaException.class);
        assertThatThrownBy(() -> verificador.verificarEntrada(desafio, credencial, new RespuestaEntrada(
                buena.idCredencial(), null, buena.datosCliente(), buena.firma())))
                .isInstanceOf(HuellaNoValidaException.class);
    }

    @Test
    void un_contador_que_retrocede_delata_una_llave_copiada() {
        CredencialHuella credencial = registrada();
        CredencialHuella yaUsada = credencial.conUso(10, Instant.now());
        String desafio = verificador.nuevoDesafio();

        assertThatThrownBy(() -> verificador.verificarEntrada(desafio, yaUsada, equipo.firmar(desafio)))
                .isInstanceOf(HuellaNoValidaException.class);
    }
}
