package pe.agroruta.domain.model;

import java.time.Instant;

/*
 * DNI del conductor (Ley 29733). QUÉ ES: la prueba de que el conductor autorizó (o retiró) que se consulte su DNI en
 * RENIEC: el texto exacto que se le leyó, su versión, cuándo, quién lo registró y por qué medio. No se borra ni se edita.
 * Es aparte de la del comprador porque la finalidad (y por eso el texto) es otra.
 */
public record ConstanciaConductor(Long idConstancia, Long idTransportista, String documento,
                                  ConstanciaConsentimiento.Accion accion, String versionTexto, String texto,
                                  MedioConsentimiento medio, String registradaPor, Instant registradaEn) {

    /** Sube la versión cada vez que cambie el texto: las constancias viejas guardan el que se leyó entonces. */
    public static final String VERSION_VIGENTE = "1";

    public static final String TEXTO_VIGENTE = "Autorizo a este negocio a consultar mi DNI en RENIEC, a través del "
            + "servicio de consulta que usa AgroRuta, solo para comprobar mi identidad como conductor de sus envíos. "
            + "No se usará para otra cosa. Puedo retirar esta autorización cuando quiera "
            + "(Ley 29733, de protección de datos personales).";

    public ConstanciaConductor {
        if (idTransportista == null || accion == null || medio == null) {
            throw new DominioException("La constancia necesita el conductor, la acción y el medio");
        }
        if (registradaPor == null || registradaPor.isBlank()) {
            throw new DominioException("La constancia necesita saber quién la registró");
        }
    }

    public static ConstanciaConductor otorga(Long idTransportista, String documento, MedioConsentimiento medio,
                                             String registradaPor, Instant cuando) {
        return new ConstanciaConductor(null, idTransportista, documento, ConstanciaConsentimiento.Accion.OTORGA,
                VERSION_VIGENTE, TEXTO_VIGENTE, medio, registradaPor, cuando);
    }

    public static ConstanciaConductor retira(Long idTransportista, String documento, MedioConsentimiento medio,
                                             String registradaPor, Instant cuando) {
        return new ConstanciaConductor(null, idTransportista, documento, ConstanciaConsentimiento.Accion.RETIRA,
                VERSION_VIGENTE, ConstanciaConsentimiento.TEXTO_RETIRO, medio, registradaPor, cuando);
    }
}
