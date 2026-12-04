package pe.agroruta.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.model.Plan;
import pe.agroruta.domain.model.VigenciaDocumento;
import pe.agroruta.domain.port.in.RevisarTransporteUseCase;
import pe.agroruta.domain.port.out.NegocioRepositoryPort;

class RevisorTransporteTest {

    private final List<String> revisados = new ArrayList<>();

    private final NegocioRepositoryPort negocios = new NegocioRepositoryPort() {
        @Override
        public boolean existePorIdentificador(String identificadorNegocio) {
            return true;
        }

        @Override
        public Optional<Negocio> buscarActivoPorIdentificador(String identificadorNegocio) {
            return Optional.empty();
        }

        @Override
        public List<Negocio> listarActivos() {
            return List.of(new Negocio(1L, "chacra_real", "Chacra real", Plan.CHACRA, true),
                    new Negocio(2L, "chacra_demo", "Chacra de simulación", Plan.CHACRA, true));
        }

        @Override
        public Negocio guardar(Negocio negocio) {
            return negocio;
        }
    };

    private final RevisarTransporteUseCase revisar = new RevisarTransporteUseCase() {
        @Override
        public VigenciaDocumento revisarSoat(Long idVehiculo) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VigenciaDocumento revisarLicencia(Long idTransportista) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int revisarAntiguas(int maximo) {
            revisados.add(TenantContext.actual().orElse("sin negocio"));
            return 0;
        }

        @Override
        public Map<Long, VigenciaDocumento> vigencias(VigenciaDocumento.Tipo tipo) {
            return Map.of();
        }
    };

    @Test
    void sin_lista_no_revisa_ningun_negocio() {
        new RevisorTransporte(negocios, revisar, "").revisar();

        assertThat(revisados).isEmpty();
    }

    @Test
    void solo_revisa_los_negocios_de_la_lista() {
        new RevisorTransporte(negocios, revisar, " chacra_real , otro_que_no_existe").revisar();

        assertThat(revisados).containsExactly("chacra_real");
    }
}
