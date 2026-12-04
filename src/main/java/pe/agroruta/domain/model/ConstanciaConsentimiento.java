package pe.agroruta.domain.model;

import java.time.Instant;

/*
 * DNI/RUC (Ley 29733). QUÉ ES: la prueba de que la persona autorizó (o retiró) que se consulten sus datos: el texto
 * exacto que se le leyó, su versión, cuándo, quién lo registró y por qué medio. No se borra ni se edita.
 */
public record ConstanciaConsentimiento(Long idConstancia, Long idComprador, String documento, Accion accion,
                                       String versionTexto, String texto, MedioConsentimiento medio,
                                       String registradaPor, Instant registradaEn) {

    public enum Accion {
        OTORGA,
        RETIRA
    }

    /** Sube la versión cada vez que cambie el texto: las constancias viejas guardan el que se leyó entonces. */
    public static final String VERSION_VIGENTE = "1";

    public static final String TEXTO_VIGENTE = "Autorizo a este negocio a consultar mi DNI o RUC en RENIEC o SUNAT, "
            + "a través del servicio de consulta que usa AgroRuta, solo para comprobar mi nombre al venderme y emitir "
            + "mis comprobantes. No se usará para otra cosa. Puedo retirar esta autorización cuando quiera "
            + "(Ley 29733, de protección de datos personales).";

    public static final String TEXTO_RETIRO = "La persona retiró su autorización para consultar sus datos.";

    public ConstanciaConsentimiento {
        if (idComprador == null || accion == null || medio == null) {
            throw new DominioException("La constancia necesita el comprador, la acción y el medio");
        }
        if (registradaPor == null || registradaPor.isBlank()) {
            throw new DominioException("La constancia necesita saber quién la registró");
        }
    }

    public static ConstanciaConsentimiento otorga(Long idComprador, String documento, MedioConsentimiento medio,
                                                  String registradaPor, Instant cuando) {
        return new ConstanciaConsentimiento(null, idComprador, documento, Accion.OTORGA, VERSION_VIGENTE,
                TEXTO_VIGENTE, medio, registradaPor, cuando);
    }

    public static ConstanciaConsentimiento retira(Long idComprador, String documento, MedioConsentimiento medio,
                                                  String registradaPor, Instant cuando) {
        return new ConstanciaConsentimiento(null, idComprador, documento, Accion.RETIRA, VERSION_VIGENTE,
                TEXTO_RETIRO, medio, registradaPor, cuando);
    }
}
