package pe.agroruta.domain.model;

/*
 * DNI/RUC. QUÉ ES: SUNAT tiene el RUC como no ACTIVO o no HABIDO. La web responde 422, como cuando no existe, y la
 * pantalla pregunta si se guarda de todos modos.
 */
public class RucObservadoException extends DominioException {

    public RucObservadoException(String observacion) {
        super(observacion);
    }
}
