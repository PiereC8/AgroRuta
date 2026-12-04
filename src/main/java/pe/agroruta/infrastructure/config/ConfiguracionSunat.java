package pe.agroruta.infrastructure.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

/**
 * Cómo conectarse directo a SUNAT. El certificado (.pfx/.p12) llega en base64 (SUNAT_CERTIFICADO, cómodo en Render) o
 * como ruta a un archivo fuera del proyecto (SUNAT_CERTIFICADO_RUTA). Nada de esto se escribe en registros.
 */
public record ConfiguracionSunat(String urlEnvio, String urlConsulta, String usuario, String clave,
                                 String certificadoBase64, String certificadoRuta, String certificadoClave) {

    public static final String URL_BETA = "https://e-beta.sunat.gob.pe/ol-ti-itcpfegem-beta/billService";

    /** Una variable vacía en el .env vale como no puesta: se usa el ambiente beta y su usuario de pruebas. */
    public ConfiguracionSunat {
        urlEnvio = vacio(urlEnvio) ? URL_BETA : urlEnvio.strip();
        usuario = vacio(usuario) ? "MODDATOS" : usuario.strip();
        clave = vacio(clave) ? "moddatos" : clave;
        certificadoClave = certificadoClave == null ? "" : certificadoClave;
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }

    /** La dirección del ambiente de pruebas de SUNAT contiene «beta». */
    public boolean esBeta() {
        return urlEnvio != null && urlEnvio.contains("beta");
    }

    public byte[] certificado() {
        if (certificadoBase64 != null && !certificadoBase64.isBlank()) {
            return Base64.getMimeDecoder().decode(certificadoBase64.strip());
        }
        if (certificadoRuta != null && !certificadoRuta.isBlank()) {
            try {
                return Files.readAllBytes(Path.of(certificadoRuta.strip()));
            } catch (IOException e) {
                throw new IllegalStateException("No se pudo leer el certificado de SUNAT_CERTIFICADO_RUTA", e);
            }
        }
        throw new IllegalStateException(
                "Con COMPROBANTES_PROVEEDOR=sunat hay que definir SUNAT_CERTIFICADO o SUNAT_CERTIFICADO_RUTA");
    }

    @Override
    public String toString() {
        return "ConfiguracionSunat[" + urlEnvio + ", usuario " + usuario + "]";
    }
}
