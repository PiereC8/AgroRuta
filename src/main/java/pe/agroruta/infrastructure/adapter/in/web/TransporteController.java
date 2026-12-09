package pe.agroruta.infrastructure.adapter.in.web;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
import pe.agroruta.domain.model.ConstanciaConductor;
import pe.agroruta.domain.model.MedioConsentimiento;
import pe.agroruta.domain.model.PermisoVerificacion;
import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.Vehiculo;
import pe.agroruta.domain.model.VigenciaDocumento;
import pe.agroruta.domain.port.in.AdministrarTransporteUseCase;
import pe.agroruta.domain.port.in.RevisarTransporteUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt.DatosToken;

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
    public TransportistaRespuesta registrarTransportista(@Valid @RequestBody TransportistaSolicitud solicitud,
                                                         @AuthenticationPrincipal DatosToken usuario) {
        return TransportistaRespuesta.de(transporte.registrarTransportista(solicitud.nombreTransportista(),
                solicitud.telefonoTransportista(), solicitud.dniTransportista(), solicitud.permiso(usuario)),
                null, hoy());
    }

    /** Lo que dice RENIEC del DNI del conductor. Por POST para que el número no quede en las direcciones. */
    @PostMapping("/api/transportistas/consultar-dni")
    public CompradorController.ConsultaRespuesta consultarDni(@Valid @RequestBody DniSolicitud solicitud) {
        return CompradorController.ConsultaRespuesta.de(transporte.consultarDni(solicitud.dni(),
                solicitud.autorizado()), solicitud.nombreEscrito(), null);
    }

    /** Ley 29733: las constancias de autorización del conductor, de la más nueva a la más vieja. */
    @GetMapping("/api/transportistas/{idTransportista}/constancias")
    public List<ConstanciaRespuesta> constancias(@PathVariable Long idTransportista) {
        return transporte.constancias(idTransportista).stream().map(ConstanciaRespuesta::de).toList();
    }

    @PutMapping("/api/transportistas/{idTransportista}")
    public TransportistaRespuesta editarTransportista(@PathVariable Long idTransportista,
                                                      @Valid @RequestBody TransportistaSolicitud solicitud,
                                                      @AuthenticationPrincipal DatosToken usuario) {
        return TransportistaRespuesta.de(transporte.editarTransportista(idTransportista,
                        solicitud.nombreTransportista(), solicitud.telefonoTransportista(),
                        solicitud.dniTransportista(), solicitud.permiso(usuario)),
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

    /** autorizado, medio y sinVerificar son del DNI: si el conductor autorizó consultarlo en RENIEC (Ley 29733). */
    public record TransportistaSolicitud(@NotBlank String nombreTransportista, String telefonoTransportista,
                                         String dniTransportista, boolean sinVerificar, boolean autorizado,
                                         MedioConsentimiento medio) {
        PermisoVerificacion permiso(DatosToken usuario) {
            return new PermisoVerificacion(autorizado, sinVerificar, medio,
                    usuario == null ? null : usuario.nombreUsuario());
        }
    }

    /** nombreEscrito es opcional: sirve para decir si coincide con el de RENIEC. */
    public record DniSolicitud(@NotBlank String dni, boolean autorizado, String nombreEscrito) {
    }

    public record ConstanciaRespuesta(String accion, String documento, String versionTexto, String texto,
                                      MedioConsentimiento medio, String registradaPor, Instant registradaEn) {
        static ConstanciaRespuesta de(ConstanciaConductor c) {
            return new ConstanciaRespuesta(c.accion().name(), c.documento(), c.versionTexto(), c.texto(), c.medio(),
                    c.registradaPor(), c.registradaEn());
        }
    }

    public record TransportistaRespuesta(Long idTransportista, String nombreTransportista,
                                         String telefonoTransportista, String dniTransportista,
                                         VigenciaRespuesta licencia, boolean verificado, boolean autorizado) {
        static TransportistaRespuesta de(Transportista transportista, VigenciaDocumento licencia, LocalDate hoy) {
            return new TransportistaRespuesta(transportista.idTransportista(), transportista.nombreTransportista(),
                    transportista.telefonoTransportista(), transportista.dniTransportista(),
                    licencia == null ? null : VigenciaRespuesta.de(licencia, hoy),
                    transportista.dniVerificadoEn() != null, transportista.autorizacionDatosEn() != null);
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
