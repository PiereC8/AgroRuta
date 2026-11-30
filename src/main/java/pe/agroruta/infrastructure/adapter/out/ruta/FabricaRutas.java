package pe.agroruta.infrastructure.adapter.out.ruta;

import java.time.Duration;

import pe.agroruta.domain.port.out.RutaPort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/**
 * Simple Factory: decide qué adaptador de rutas se usa. «lineal» da una línea recta sin llamar a nadie; cualquier
 * otro valor usa OSRM, con un cliente HTTP de tiempos cortos (3 s de conexión, 6 s en total) para que, si OSRM
 * tarda, el seguimiento use la línea recta de respaldo.
 */
public final class FabricaRutas {

    public static final String LINEAL = "lineal";

    private FabricaRutas() {
    }

    public static RutaPort crear(String proveedor, String urlBase) {
        if (LINEAL.equalsIgnoreCase(proveedor.trim())) {
            return new RutaLinealAdapter();
        }
        return new RutaOsrmAdapter(new ClienteHttp(Duration.ofSeconds(3), Duration.ofSeconds(6)), urlBase);
    }
}
