package pe.agroruta.domain.model;

/** Cómo dio (o retiró) la persona su autorización para consultar sus datos. */
public enum MedioConsentimiento {
    /** Lo dijo frente a quien la registró. */
    PRESENCIAL,
    /** Lo escribió por mensaje (WhatsApp, correo...). */
    MENSAJE
}
