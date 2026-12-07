package pe.agroruta.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.port.out.VerificadorHuellaPort;

class ProveedoresExternosConfigTest {

    private final ProveedoresExternosConfig config = new ProveedoresExternosConfig();

    @Test
    void la_huella_usa_solo_el_origen_de_cada_direccion() {
        assertThat(ProveedoresExternosConfig.origen("https://agroruta.vercel.app/login.html"))
                .isEqualTo("https://agroruta.vercel.app");
        assertThat(ProveedoresExternosConfig.origen("http://localhost:8080/")).isEqualTo("http://localhost:8080");

        VerificadorHuellaPort verificador = config.verificadorHuellaPort(
                List.of(" https://agroruta.vercel.app/ ", "", "http://localhost:8080"));
        assertThat(verificador.dominio()).isEqualTo("agroruta.vercel.app");
    }

    @Test
    void sin_direcciones_la_huella_queda_en_localhost() {
        assertThat(config.verificadorHuellaPort(List.of("")).dominio()).isEqualTo("localhost");
    }
}
