package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;

import org.junit.jupiter.api.Test;

import pe.agroruta.application.service.Falsos.TransporteEnMemoria;
import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.Transportista;

class AdministrarTransporteServiceTest {

    private final TransporteEnMemoria transporte = new TransporteEnMemoria();
    private final AdministrarTransporteService servicio = new AdministrarTransporteService(transporte,
            d -> ResultadoDocumento.de(ResultadoDocumento.Estado.DESACTIVADO), Clock.systemUTC());

    @Test
    void editaElNombreYElTelefonoDelTransportista() {
        Transportista registrado = servicio.registrarTransportista("Juan Condori", "963 118 245");

        Transportista editado = servicio.editarTransportista(registrado.idTransportista(), " Juan Condori Ticona ",
                "952 000 111");

        assertThat(editado.nombreTransportista()).isEqualTo("Juan Condori Ticona");
        assertThat(transporte.buscarTransportista(registrado.idTransportista()).orElseThrow().telefonoTransportista())
                .isEqualTo("952 000 111");
    }

    @Test
    void permiteQuitarElTelefono() {
        Transportista registrado = servicio.registrarTransportista("Rosa Choque", "951 604 392");

        assertThat(servicio.editarTransportista(registrado.idTransportista(), "Rosa Choque", " ")
                .telefonoTransportista()).isNull();
    }

    @Test
    void rechazaUnTelefonoInvalidoSinCambiarNada() {
        Transportista registrado = servicio.registrarTransportista("Luis Apaza", "974 225 618");

        assertThatThrownBy(() -> servicio.editarTransportista(registrado.idTransportista(), "Luis Apaza", "abc"))
                .isInstanceOf(DominioException.class);
        assertThat(transporte.buscarTransportista(registrado.idTransportista()).orElseThrow().telefonoTransportista())
                .isEqualTo("974 225 618");
    }

    @Test
    void noRegistraDosConductoresConElMismoDni() {
        servicio.registrarTransportista("Juan Condori", null, "12345678");

        assertThatThrownBy(() -> servicio.registrarTransportista("Pedro Mamani", null, " 12345678 "))
                .isInstanceOf(ConflictoDominioException.class);
        assertThat(transporte.listarTransportistas()).hasSize(1);
    }

    @Test
    void noEditaUnConductorConElDniDeOtro() {
        servicio.registrarTransportista("Juan Condori", null, "12345678");
        Transportista otro = servicio.registrarTransportista("Pedro Mamani", null, "87654321");

        assertThatThrownBy(() -> servicio.editarTransportista(otro.idTransportista(), "Pedro Mamani", null,
                "12345678")).isInstanceOf(ConflictoDominioException.class);
        assertThat(transporte.buscarTransportista(otro.idTransportista()).orElseThrow().dniTransportista())
                .isEqualTo("87654321");
    }

    @Test
    void permiteGuardarElConductorConSuPropioDni() {
        Transportista registrado = servicio.registrarTransportista("Juan Condori", null, "12345678");

        assertThat(servicio.editarTransportista(registrado.idTransportista(), "Juan Condori Ticona", null,
                "12345678").dniTransportista()).isEqualTo("12345678");
    }

    @Test
    void noEditaUnTransportistaQueNoExiste() {
        assertThatThrownBy(() -> servicio.editarTransportista(99L, "Nadie", null))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }
}
