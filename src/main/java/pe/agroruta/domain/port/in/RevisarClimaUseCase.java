package pe.agroruta.domain.port.in;

public interface RevisarClimaUseCase {

    /** Revisa los envíos activos del negocio y avisa si hay clima grave. Repetirlo no repite los correos. */
    void revisar();
}
