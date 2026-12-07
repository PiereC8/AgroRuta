package pe.agroruta.domain.port.in;

/*
 * VÍAS BLOQUEADAS. PUERTO DE ENTRADA: lo llama ViasController. Lo cumple ViasBloqueadasService.
 */

import java.util.List;

import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.TipoVia;
import pe.agroruta.domain.model.ViaBloqueada;

public interface ReportarViaUseCase {

    /** Una vía vigente como la ve un negocio: «propia» si la reportó él (solo esas puede retirar). */
    record ViaVista(ViaBloqueada via, boolean propia) {
    }

    /** El Dueño u Operador marca un punto en el mapa. */
    ViaBloqueada reportarDesdeNegocio(String identificadorNegocio, String usuario, Coordenada punto, TipoVia tipo,
                                      String descripcion);

    /** El conductor reporta desde su página, en el punto donde está. Se llama dentro del negocio del envío. */
    ViaBloqueada reportarDesdeConductor(String identificadorNegocio, Long idEnvio, Coordenada punto, TipoVia tipo,
                                        String descripcion);

    List<ViaVista> vigentes(String identificadorNegocio);

    /** «Ya pasó»: solo el negocio que la reportó puede quitarla antes de que venza. */
    void retirar(String identificadorNegocio, Long idVia);
}
