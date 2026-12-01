package pe.agroruta.domain.model;

/** El padrón no tiene ese DNI o RUC. Quien registra puede corregirlo o decidir guardarlo sin verificar. */
public class DocumentoNoEncontradoException extends DominioException {

    public DocumentoNoEncontradoException(String documento) {
        super((documento.length() == 11 ? "SUNAT no tiene registrado ese RUC" : "RENIEC no tiene registrado ese DNI")
                + ". Revisa que esté bien escrito");
    }
}
