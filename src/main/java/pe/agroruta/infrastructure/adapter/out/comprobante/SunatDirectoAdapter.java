package pe.agroruta.infrastructure.adapter.out.comprobante;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import pe.agroruta.domain.model.DatosComprobante;
import pe.agroruta.domain.model.EstadoComprobante;
import pe.agroruta.domain.model.ResultadoEmision;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.model.TipoComprobante;
import pe.agroruta.domain.port.out.ComprobantePort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/*
 * COMPROBANTES. ADAPTADOR DE SALIDA: emite directo a SUNAT, sin intermediario (SEE - Del Contribuyente).
 * FLUJO: 1) arma el XML UBL (ComprobanteUbl), 2) lo firma con el certificado (FirmaXmlSunat), 3) lo comprime en
 * RUC-TIPO-SERIE-NUMERO.zip, 4) lo manda por SOAP (sendBill) con el usuario secundario SOL, 5) lee la constancia (CDR)
 * que responde SUNAT: código 0 aceptado, desde 4000 aceptado con observaciones, el resto rechazado.
 * El mismo código sirve para el ambiente beta (usuario RUC+MODDATOS) y para producción: solo cambian la dirección,
 * el usuario y el certificado.
 */
public class SunatDirectoAdapter implements ComprobantePort {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    // Ya se envió antes (la respuesta se perdió y se reintenta).
    private static final int YA_REGISTRADO = 1033;
    private static final Pattern RESPUESTA = Pattern.compile(
            "<(?:\\w+:)?applicationResponse>([^<]+)</(?:\\w+:)?applicationResponse>");
    private static final Pattern CONTENIDO_CDR = Pattern.compile("<(?:\\w+:)?content>([^<]+)</(?:\\w+:)?content>");
    private static final Pattern FALLA_CODIGO = Pattern.compile("<faultcode>([^<]*)</faultcode>");
    private static final Pattern FALLA_TEXTO = Pattern.compile("<faultstring>([^<]*)</faultstring>");
    private static final Pattern ESTADO_CONSULTA = Pattern.compile("<(?:\\w+:)?statusCode>(\\d+)</(?:\\w+:)?statusCode>");
    private static final Pattern CODIGO_CDR = Pattern.compile("<cbc:ResponseCode>(\\d+)</cbc:ResponseCode>");
    private static final Pattern DESCRIPCION_CDR = Pattern.compile("<cbc:Description>([^<]*)</cbc:Description>");

    private final ClienteHttp http;
    private final String urlEnvio;
    private final String urlConsulta;
    private final DatosEmisor emisor;
    private final String usuarioSol;
    private final String claveSol;
    private final FirmaXmlSunat firma;
    private final Clock reloj;

    /**
     * @param urlConsulta servicio getStatusCdr; vacío si no hay (el ambiente beta no lo tiene)
     * @param usuarioSol  usuario secundario SOL, sin el RUC (en beta: MODDATOS)
     */
    public SunatDirectoAdapter(ClienteHttp http, String urlEnvio, String urlConsulta, DatosEmisor emisor,
                               String usuarioSol, String claveSol, byte[] certificado, String claveCertificado,
                               Clock reloj) {
        this(http, urlEnvio, urlConsulta, emisor, usuarioSol, claveSol,
                FirmaXmlSunat.desde(certificado, claveCertificado), reloj);
    }

    SunatDirectoAdapter(ClienteHttp http, String urlEnvio, String urlConsulta, DatosEmisor emisor, String usuarioSol,
                        String claveSol, FirmaXmlSunat firma, Clock reloj) {
        this.http = http;
        this.urlEnvio = urlEnvio;
        this.urlConsulta = urlConsulta == null ? "" : urlConsulta.strip();
        this.emisor = emisor;
        this.usuarioSol = usuarioSol;
        this.claveSol = claveSol;
        this.firma = firma;
        this.reloj = reloj;
    }

    @Override
    public ResultadoEmision emitir(DatosComprobante datos) {
        // PASO 1 y 2: XML y firma.
        String nombre = ComprobanteUbl.nombreArchivo(emisor.ruc(), datos);
        FirmaXmlSunat.Firmado firmado = firma.firmar(
                ComprobanteUbl.xml(emisor, datos, LocalTime.now(reloj.withZone(LIMA))));
        // PASO 3: zip con el XML adentro.
        String zip = Base64.getEncoder().encodeToString(comprimir(nombre + ".xml", firmado.xml()));
        // PASO 4: envío por SOAP.
        String cuerpo = "<ser:sendBill><fileName>" + nombre + ".zip</fileName><contentFile>" + zip
                + "</contentFile></ser:sendBill>";
        ClienteHttp.Respuesta respuesta = soap(urlEnvio, cuerpo);
        // PASO 5: la constancia o el error.
        Matcher aceptada = RESPUESTA.matcher(respuesta.cuerpo());
        if (respuesta.estado() == 200 && aceptada.find()) {
            String cdr = descomprimirXml(Base64.getMimeDecoder().decode(aceptada.group(1)));
            return deCdr(cdr, firmado);
        }
        int codigo = codigoFalla(respuesta);
        if (codigo == YA_REGISTRADO) {
            return consultar(datos.tipo(), datos.serie(), datos.numero());
        }
        String mensaje = textoFalla(respuesta);
        // 100 a 1999: SUNAT no procesó el envío (su sistema, el usuario, el zip...): se reintenta más tarde.
        if (codigo < 2000) {
            throw new ServicioExternoNoDisponibleException("SUNAT no procesó el comprobante (" + codigo + "): "
                    + mensaje);
        }
        return new ResultadoEmision(estadoPorCodigo(codigo), null, null, recortar(codigo + " - " + mensaje),
                firmado.valorResumen(), firmado.xml(), null);
    }

    /** getStatusCdr. Sin dirección de consulta (beta) no se puede saber: queda pendiente. */
    @Override
    public ResultadoEmision consultar(TipoComprobante tipo, String serie, int numero) {
        if (urlConsulta.isEmpty()) {
            return new ResultadoEmision(EstadoComprobante.PENDIENTE, null, null,
                    "Este ambiente de SUNAT no permite consultar la constancia; se volverá a enviar");
        }
        String cuerpo = "<ser:getStatusCdr><rucComprobante>" + ComprobanteUbl.texto(emisor.ruc())
                + "</rucComprobante><tipoComprobante>" + ComprobanteUbl.codigoTipo(tipo) + "</tipoComprobante>"
                + "<serieComprobante>" + ComprobanteUbl.texto(serie) + "</serieComprobante><numeroComprobante>"
                + numero + "</numeroComprobante></ser:getStatusCdr>";
        ClienteHttp.Respuesta respuesta = soap(urlConsulta, cuerpo);
        Matcher contenido = CONTENIDO_CDR.matcher(respuesta.cuerpo());
        if (respuesta.estado() == 200 && contenido.find()) {
            return deCdr(descomprimirXml(Base64.getMimeDecoder().decode(contenido.group(1))), null);
        }
        Matcher estado = ESTADO_CONSULTA.matcher(respuesta.cuerpo());
        if (respuesta.estado() == 200 && estado.find()) {
            return new ResultadoEmision(EstadoComprobante.PENDIENTE, null, null,
                    "SUNAT todavía no tiene una constancia de este comprobante (" + estado.group(1) + ")");
        }
        throw new ServicioExternoNoDisponibleException("No se pudo consultar a SUNAT: " + textoFalla(respuesta));
    }

    private ResultadoEmision deCdr(String cdr, FirmaXmlSunat.Firmado firmado) {
        Matcher codigo = CODIGO_CDR.matcher(cdr);
        Matcher descripcion = DESCRIPCION_CDR.matcher(cdr);
        EstadoComprobante estado = codigo.find() ? estadoPorCodigo(Integer.parseInt(codigo.group(1)))
                : EstadoComprobante.PENDIENTE;
        return new ResultadoEmision(estado, null, null,
                recortar(descripcion.find() ? descripcion.group(1) : "Constancia de SUNAT recibida"),
                firmado == null ? null : firmado.valorResumen(), firmado == null ? null : firmado.xml(), cdr);
    }

    private ClienteHttp.Respuesta soap(String url, String operacion) {
        String sobre = "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " xmlns:ser=\"http://service.sunat.gob.pe\""
                + " xmlns:wsse=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd\">"
                + "<soapenv:Header><wsse:Security><wsse:UsernameToken>"
                + "<wsse:Username>" + ComprobanteUbl.texto(emisor.ruc() + usuarioSol) + "</wsse:Username>"
                + "<wsse:Password>" + ComprobanteUbl.texto(claveSol) + "</wsse:Password>"
                + "</wsse:UsernameToken></wsse:Security></soapenv:Header>"
                + "<soapenv:Body>" + operacion + "</soapenv:Body></soapenv:Envelope>";
        return http.enviarCon("POST", url, sobre, "text/xml; charset=utf-8", "SOAPAction", "");
    }

    /** Códigos de SUNAT: 0 aceptado, desde 4000 aceptado con observaciones, el resto es un rechazo. */
    static EstadoComprobante estadoPorCodigo(int codigo) {
        if (codigo == 0) {
            return EstadoComprobante.ACEPTADO;
        }
        return codigo >= 4000 ? EstadoComprobante.OBSERVADO : EstadoComprobante.RECHAZADO;
    }

    private static int codigoFalla(ClienteHttp.Respuesta respuesta) {
        Matcher m = FALLA_CODIGO.matcher(respuesta.cuerpo() == null ? "" : respuesta.cuerpo());
        // Sin código legible (una página de error, un 503...) se trata como «no procesado».
        if (!m.find()) {
            return 0;
        }
        // El código son los dígitos del final: «soap-env:Client.0306» es 306.
        String codigo = m.group(1);
        int inicio = codigo.length();
        while (inicio > 0 && Character.isDigit(codigo.charAt(inicio - 1))) {
            inicio--;
        }
        return inicio == codigo.length() ? 0 : Integer.parseInt(codigo.substring(inicio));
    }

    private static String textoFalla(ClienteHttp.Respuesta respuesta) {
        Matcher m = FALLA_TEXTO.matcher(respuesta.cuerpo() == null ? "" : respuesta.cuerpo());
        return m.find() ? m.group(1).strip() : "SUNAT respondió con el estado " + respuesta.estado();
    }

    private static byte[] comprimir(String nombre, String xml) {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(nombre));
            zip.write(xml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.finish();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo comprimir el comprobante", e);
        }
    }

    /** El CDR llega como zip con un R-...xml adentro (a veces también una carpeta vacía). */
    private static String descomprimirXml(byte[] zip) {
        try (ZipInputStream entrada = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e = entrada.getNextEntry(); e != null; e = entrada.getNextEntry()) {
                if (!e.isDirectory() && e.getName().toLowerCase().endsWith(".xml")) {
                    return new String(entrada.readNBytes(5_000_000), StandardCharsets.UTF_8);
                }
            }
        } catch (IOException e) {
            throw new ServicioExternoNoDisponibleException("SUNAT devolvió una constancia ilegible", e);
        }
        throw new ServicioExternoNoDisponibleException("SUNAT devolvió una constancia vacía");
    }

    private static String recortar(String texto) {
        return texto.length() > 250 ? texto.substring(0, 250) : texto;
    }
}
