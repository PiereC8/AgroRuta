package pe.agroruta.infrastructure.adapter.out.transporte;

import java.util.Optional;

import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.port.out.PadronTransportePort;

/** Sin dirección de agroruta-integraciones no se revisa nada; el despacho usa solo lo ya guardado. */
public class TransporteApagado implements PadronTransportePort {

    @Override
    public Optional<Datos> soat(String placa) {
        throw new ServicioExternoNoDisponibleException("La revisión de SOAT y licencias no está configurada");
    }

    @Override
    public Optional<Datos> licencia(String dni) {
        throw new ServicioExternoNoDisponibleException("La revisión de SOAT y licencias no está configurada");
    }

    @Override
    public boolean simulado() {
        return false;
    }
}
