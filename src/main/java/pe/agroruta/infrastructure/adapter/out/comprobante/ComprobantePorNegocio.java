package pe.agroruta.infrastructure.adapter.out.comprobante;

import java.time.Clock;
import java.util.function.Function;
import java.util.function.Supplier;

import pe.agroruta.domain.model.DatosComprobante;
import pe.agroruta.domain.model.ResultadoEmision;
import pe.agroruta.domain.model.TipoComprobante;
import pe.agroruta.domain.port.out.ComprobantePort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/**
 * Emite con los datos fiscales del negocio actual (ver {@link EmisorPorNegocio}). El adaptador real se arma en cada
 * envío con el emisor del momento: facturaciondirecta.com o directo a SUNAT.
 */
public class ComprobantePorNegocio implements ComprobantePort {

    private final Supplier<DatosEmisor> emisor;
    private final Function<DatosEmisor, ComprobantePort> fabrica;

    public ComprobantePorNegocio(Supplier<DatosEmisor> emisor, Function<DatosEmisor, ComprobantePort> fabrica) {
        this.emisor = emisor;
        this.fabrica = fabrica;
    }

    /** Por facturaciondirecta.com (ambiente beta de SUNAT). */
    public ComprobantePorNegocio(ClienteHttp http, String urlBase, Supplier<DatosEmisor> emisor, Clock reloj) {
        this(emisor, datos -> new FacturacionDirectaAdapter(http, urlBase, datos, reloj));
    }

    @Override
    public ResultadoEmision emitir(DatosComprobante datos) {
        return fabrica.apply(emisor.get()).emitir(datos);
    }

    @Override
    public ResultadoEmision consultar(TipoComprobante tipo, String serie, int numero) {
        return fabrica.apply(emisor.get()).consultar(tipo, serie, numero);
    }
}
