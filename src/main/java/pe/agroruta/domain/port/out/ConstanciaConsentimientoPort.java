package pe.agroruta.domain.port.out;

import java.util.List;

import pe.agroruta.domain.model.ConstanciaConsentimiento;

/** Guarda las constancias de autorización. Solo se agregan: nunca se cambian ni se borran. */
public interface ConstanciaConsentimientoPort {

    void guardar(ConstanciaConsentimiento constancia);

    /** De la más nueva a la más vieja. */
    List<ConstanciaConsentimiento> deComprador(Long idComprador);
}
