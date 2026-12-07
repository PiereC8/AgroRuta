package pe.agroruta.domain.port.out;

/*
 * VÍAS BLOQUEADAS. PUERTO DE SALIDA: lo cumple ViaBloqueadaJdbcAdapter (base de la plataforma, V8__via_bloqueada.sql).
 */

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.ViaBloqueada;

public interface ViaBloqueadaRepositoryPort {

    ViaBloqueada guardar(ViaBloqueada via);

    /** Las que no vencieron ni se retiraron, de todos los negocios. */
    List<ViaBloqueada> vigentes(Instant ahora);

    Optional<ViaBloqueada> buscar(Long idVia);

    void retirar(Long idVia, Instant ahora);

    /** Cuántas reportó un negocio desde ese momento (tope contra reportes en masa). */
    int contarDesde(String identificadorNegocio, Instant desde);
}
