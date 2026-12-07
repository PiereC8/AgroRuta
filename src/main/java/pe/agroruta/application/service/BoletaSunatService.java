package pe.agroruta.application.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.Archivo;
import pe.agroruta.domain.model.BoletaSunat;
import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.EstadoPago;
import pe.agroruta.domain.model.Pago;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.SesionEnlace;
import pe.agroruta.domain.model.TipoEnlace;
import pe.agroruta.domain.port.in.BoletaSunatUseCase;
import pe.agroruta.domain.port.out.BoletaSunatRepositoryPort;
import pe.agroruta.domain.port.out.EnvioRepositoryPort;
import pe.agroruta.domain.port.out.LiquidacionRepositoryPort;
import pe.agroruta.domain.port.out.PagoRepositoryPort;

public class BoletaSunatService implements BoletaSunatUseCase {

    private final BoletaSunatRepositoryPort boletas;
    private final PagoRepositoryPort pagos;
    private final EnvioRepositoryPort envios;
    private final LiquidacionRepositoryPort liquidaciones;
    private final Clock reloj;

    public BoletaSunatService(BoletaSunatRepositoryPort boletas, PagoRepositoryPort pagos, EnvioRepositoryPort envios,
                              LiquidacionRepositoryPort liquidaciones, Clock reloj) {
        this.boletas = boletas;
        this.pagos = pagos;
        this.envios = envios;
        this.liquidaciones = liquidaciones;
        this.reloj = reloj;
    }

    @Override
    public BoletaSunat registrar(Long idPago, String serie, Integer numero, LocalDate fechaEmision, byte[] pdf,
                                 String usuarioRegistro) {
        Pago pago = pagos.buscarPorId(idPago)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el pago " + idPago));
        if (pago.estadoPago() != EstadoPago.APROBADO) {
            throw new ConflictoDominioException("Solo se registra la boleta de un pago aprobado");
        }
        if (boletas.buscarPorPago(idPago).isPresent()) {
            throw new ConflictoDominioException("El pago " + idPago + " ya tiene su boleta de SUNAT registrada");
        }
        BoletaSunat boleta = BoletaSunat.registrar(idPago, serie, numero, fechaEmision, pdf, usuarioRegistro,
                reloj.instant(), LocalDate.now(reloj));
        if (boletas.existeNumero(boleta.serie(), boleta.numero())) {
            throw new ConflictoDominioException("La boleta " + boleta.numeroCompleto() + " ya está registrada en otro pago");
        }
        return boletas.guardar(boleta, pdf);
    }

    @Override
    public List<BoletaSunat> listar() {
        return boletas.listar();
    }

    @Override
    public Optional<BoletaSunat> dePago(Long idPago) {
        return boletas.buscarPorPago(idPago);
    }

    @Override
    public Archivo pdfDePago(Long idPago) {
        BoletaSunat boleta = boletas.buscarPorPago(idPago).orElseThrow(
                () -> new RecursoNoEncontradoException("El pago " + idPago + " no tiene boleta de SUNAT registrada"));
        byte[] pdf = boletas.pdfDePago(idPago).orElseThrow(
                () -> new RecursoNoEncontradoException("No se encontró el PDF de la boleta " + boleta.numeroCompleto()));
        return new Archivo("boleta-sunat-" + boleta.numeroCompleto() + ".pdf", "application/pdf", pdf);
    }

    @Override
    public Optional<BoletaSunat> delComprador(SesionEnlace sesion) {
        return pagoAprobadoDelComprador(sesion).flatMap(p -> boletas.buscarPorPago(p.idPago()));
    }

    @Override
    public Archivo pdfDelComprador(SesionEnlace sesion) {
        Pago pago = pagoAprobadoDelComprador(sesion)
                .orElseThrow(() -> new RecursoNoEncontradoException("Este pedido todavía no tiene boleta"));
        return pdfDePago(pago.idPago());
    }

    private Optional<Pago> pagoAprobadoDelComprador(SesionEnlace sesion) {
        if (sesion == null || sesion.tipoEnlace() != TipoEnlace.COMPRADOR) {
            throw new DominioException("Este enlace no permite ver la boleta");
        }
        return envios.buscarPorId(sesion.idEnvio())
                .flatMap(envio -> liquidaciones.buscarPorEnvio(envio.idEnvio()))
                .flatMap(liquidacion -> pagos.ultimoDeLiquidacion(liquidacion.idLiquidacion()))
                .filter(pago -> pago.estadoPago() == EstadoPago.APROBADO);
    }
}
