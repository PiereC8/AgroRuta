package pe.agroruta.infrastructure.adapter.in.web;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.Vehiculo;
import pe.agroruta.domain.model.VigenciaDocumento;
import pe.agroruta.domain.port.in.AdministrarTransporteUseCase;
import pe.agroruta.domain.port.in.RevisarTransporteUseCase;

// RFF-04: API /api/transportistas y /api/vehiculos.
// Integración (2): cada fila trae lo último que se sabe del SOAT o de la licencia, y se puede revisar al momento.
@RestController
public class TransporteController {

    private final AdministrarTransporteUseCase transporte;
    private final RevisarTransporteUseCase revisar;
    private final Clock reloj;

    public TransporteController(AdministrarTransporteUseCase transporte, RevisarTransporteUseCase revisar,
                                Clock reloj) {
        this.transporte = transporte;
        this.revisar = revisar;
        this.reloj = reloj;
    }

    @PostMapping("/api/transportistas")
    @ResponseStatus(HttpStatus.CREATED)
    public TransportistaRespuesta registrarTransportista(@Valid @RequestBody TransportistaSolicitud solicitud) {
        return TransportistaRespuesta.de(transporte.registrarTransportista(solicitud.nombreTransportista(),
                solicitud.telefonoTransportista(), solicitud.dniTransportista()), null, hoy());
    }

    @PutMapping("/api/transportistas/{idTransportista}")
    public TransportistaRespuesta editarTransportista(@PathVariable Long idTransportista,
                                                      @Valid @RequestBody TransportistaSolicitud solicitud) {
        return TransportistaRespuesta.de(transporte.editarTransportista(idTransportista,
                        solicitud.nombreTransportista(), solicitud.telefonoTransportista(),
                        solicitud.dniTransportista()),
                revisar.vigencias(VigenciaDocumento.Tipo.LICENCIA).get(idTransportista), hoy());
    }

    @GetMapping("/api/transportistas")
    public List<TransportistaRespuesta> listarTransportistas() {
        Map<Long, VigenciaDocumento> licencias = revisar.vigencias(VigenciaDocumento.Tipo.LICENCIA);
        LocalDate hoy = hoy();
        return transporte.listarTransportistas().stream()
                .map(t -> TransportistaRespuesta.de(t, licencias.get(t.idTransportista()), hoy))
                .toList();
    }

    @PostMapping("/api/transportistas/{idTransportista}/revision")
    public VigenciaRespuesta revisarLicencia(@PathVariable Long idTransportista) {
        return VigenciaRespuesta.de(revisar.revisarLicencia(idTransportista), hoy());
    }

    @PostMapping("/api/vehiculos")
    @ResponseStatus(HttpStatus.CREATED)
    public VehiculoRespuesta registrarVehiculo(@Valid @RequestBody VehiculoSolicitud solicitud) {
        return VehiculoRespuesta.de(transporte.registrarVehiculo(
                solicitud.idTransportista(), solicitud.placaVehiculo(), solicitud.capacidadKg()), null, hoy());
    }

    @GetMapping("/api/vehiculos")
    public List<VehiculoRespuesta> listarVehiculos() {
        Map<Long, VigenciaDocumento> soats = revisar.vigencias(VigenciaDocumento.Tipo.SOAT);
        LocalDate hoy = hoy();
        return transporte.listarVehiculos().stream()
                .map(v -> VehiculoRespuesta.de(v, soats.get(v.idVehiculo()), hoy))
                .toList();
    }

    @PostMapping("/api/vehiculos/{idVehiculo}/revision")
    public VigenciaRespuesta revisarSoat(@PathVariable Long idVehiculo) {
        return VigenciaRespuesta.de(revisar.revisarSoat(idVehiculo), hoy());
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj);
    }

    public record TransportistaSolicitud(@NotBlank String nombreTransportista, String telefonoTransportista,
                                         String dniTransportista) {
    }

    public record TransportistaRespuesta(Long idTransportista, String nombreTransportista,
                                         String telefonoTransportista, String dniTransportista,
                                         VigenciaRespuesta licencia) {
        static TransportistaRespuesta de(Transportista transportista, VigenciaDocumento licencia, LocalDate hoy) {
            return new TransportistaRespuesta(transportista.idTransportista(), transportista.nombreTransportista(),
                    transportista.telefonoTransportista(), transportista.dniTransportista(),
                    licencia == null ? null : VigenciaRespuesta.de(licencia, hoy));
        }
    }

    public record VehiculoSolicitud(@NotNull Long idTransportista, @NotBlank String placaVehiculo,
                                    @NotNull BigDecimal capacidadKg) {
    }

    public record VehiculoRespuesta(Long idVehiculo, Long idTransportista, String placaVehiculo,
                                    BigDecimal capacidadKg, VigenciaRespuesta soat) {
        static VehiculoRespuesta de(Vehiculo vehiculo, VigenciaDocumento soat, LocalDate hoy) {
            return new VehiculoRespuesta(vehiculo.idVehiculo(), vehiculo.idTransportista(),
                    vehiculo.placaVehiculo(), vehiculo.capacidadKg(),
                    soat == null ? null : VigenciaRespuesta.de(soat, hoy));
        }
    }

    /** situacion: VIGENTE, POR_VENCER, VENCIDO o NO_ENCONTRADO; mensaje listo para mostrar. */
    public record VigenciaRespuesta(String situacion, String mensaje, String detalle, LocalDate vence, String estado,
                                    boolean simulado, Instant revisadoEn) {
        static VigenciaRespuesta de(VigenciaDocumento v, LocalDate hoy) {
            return new VigenciaRespuesta(v.situacion(hoy).name(), v.mensaje(hoy), v.detalle(), v.vence(), v.estado(),
                    v.simulado(), v.revisadoEn());
        }
    }
}
