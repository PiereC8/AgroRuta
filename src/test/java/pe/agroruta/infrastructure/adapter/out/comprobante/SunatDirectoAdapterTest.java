package pe.agroruta.infrastructure.adapter.out.comprobante;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMValidateContext;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

import com.sun.net.httpserver.HttpServer;

import pe.agroruta.domain.model.Comprobante;
import pe.agroruta.domain.model.ComprobanteImpreso;
import pe.agroruta.domain.model.DatosComprobante;
import pe.agroruta.domain.model.Dinero;
import pe.agroruta.domain.model.EstadoComprobante;
import pe.agroruta.domain.model.ResultadoEmision;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.model.TipoComprobante;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

class SunatDirectoAdapterTest {

    private static final DatosEmisor EMISOR = new DatosEmisor("20000000001", "AGRORUTA DEMO", "AGRORUTA",
            "AV. BOLOGNESI 100", "230101", "TACNA", "TACNA", "TACNA");
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-03T15:30:00Z"), ZoneOffset.UTC);

    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String respuesta = "";
    private volatile String recibido;

    private static byte[] certificado;

    /** Certificado de prueba autofirmado, creado con el keytool de Java: no se guarda ninguna llave en el repo. */
    @BeforeAll
    static void crearCertificado(@TempDir Path carpeta) throws Exception {
        Path archivo = carpeta.resolve("prueba.p12");
        String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
        Process proceso = new ProcessBuilder(keytool, "-genkeypair", "-alias", "prueba", "-keyalg", "RSA",
                "-keysize", "2048", "-validity", "30", "-dname", "CN=AGRORUTA PRUEBA, O=AGRORUTA DEMO, C=PE",
                "-storetype", "PKCS12", "-keystore", archivo.toString(), "-storepass", "prueba123", "-keypass",
                "prueba123").redirectErrorStream(true).start();
        proceso.getInputStream().readAllBytes();
        assertThat(proceso.waitFor()).isZero();
        certificado = Files.readAllBytes(archivo);
    }

    private static byte[] certificado() {
        return certificado;
    }

    private static DatosComprobante boleta(String serie, int numero, LocalDate fecha) {
        return new DatosComprobante(TipoComprobante.BOLETA, serie, numero, fecha,
                new DatosComprobante.Cliente("-", "-", "CLIENTE VARIOS", null),
                List.of(new DatosComprobante.Item("KGM", "PROD-1", "Orégano & tomillo", new BigDecimal("2.000"),
                        Dinero.de("0.50"), Dinero.de("1.00"))),
                Dinero.de("1.00"));
    }

    private SunatDirectoAdapter adaptador(String urlConsulta) throws IOException {
        String base = "http://" + servidor.getAddress().getHostString() + ":" + servidor.getAddress().getPort();
        return new SunatDirectoAdapter(new ClienteHttp(Duration.ofSeconds(2), Duration.ofSeconds(5)), base + "/envio",
                urlConsulta == null ? null : base + "/consulta", EMISOR, "MODDATOS", "moddatos", certificado(),
                "prueba123", RELOJ);
    }

    @BeforeEach
    void arrancar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", x -> {
            recibido = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(estado, bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        servidor.start();
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private static String cdrComprimido(String codigo, String descripcion) throws IOException {
        String cdr = "<ar:ApplicationResponse><cac:DocumentResponse><cac:Response><cbc:ResponseCode>" + codigo
                + "</cbc:ResponseCode><cbc:Description>" + descripcion + "</cbc:Description></cac:Response>"
                + "</cac:DocumentResponse></ar:ApplicationResponse>";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("dummy/"));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("R-20000000001-03-B001-1.xml"));
            zip.write(cdr.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    private static String falla(String codigo, String texto) {
        return "<soap-env:Envelope><soap-env:Body><soap-env:Fault><faultcode>soap-env:Client." + codigo
                + "</faultcode><faultstring>" + texto + "</faultstring></soap-env:Fault></soap-env:Body>"
                + "</soap-env:Envelope>";
    }

    /** El XML que va dentro del zip enviado. */
    private String xmlEnviado() throws IOException {
        Matcher m = Pattern.compile("<contentFile>([^<]+)</contentFile>").matcher(recibido);
        assertThat(m.find()).isTrue();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(m.group(1))))) {
            ZipEntry entrada = zip.getNextEntry();
            assertThat(entrada.getName()).isEqualTo("20000000001-03-B001-1.xml");
            return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void la_boleta_va_firmada_y_la_firma_se_puede_verificar() throws Exception {
        FirmaXmlSunat firma = FirmaXmlSunat.desde(certificado(), "prueba123");
        String xml = ComprobanteUbl.xml(EMISOR, boleta("B001", 1, LocalDate.of(2026, 12, 3)), LocalTime.of(10, 30));
        FirmaXmlSunat.Firmado firmado = firma.firmar(xml);

        DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
        fabrica.setNamespaceAware(true);
        Document documento = fabrica.newDocumentBuilder()
                .parse(new ByteArrayInputStream(firmado.xml().getBytes(StandardCharsets.UTF_8)));
        NodeList firmas = documento.getElementsByTagNameNS(XMLSignature.XMLNS, "Signature");
        assertThat(firmas.getLength()).isEqualTo(1);
        DOMValidateContext contexto = new DOMValidateContext(firma.certificado().getPublicKey(), firmas.item(0));
        // SHA-1 es lo que pide SUNAT; Java solo lo bloquea al VALIDAR en modo estricto.
        contexto.setProperty("org.jcp.xml.dsig.secureValidation", Boolean.FALSE);
        assertThat(XMLSignatureFactory.getInstance("DOM").unmarshalXMLSignature(contexto).validate(contexto)).isTrue();

        assertThat(firmado.valorResumen()).matches("[A-Za-z0-9+/=]{28}");
        assertThat(firmado.xml()).contains("<cbc:InvoiceTypeCode listID=\"0101\">03</cbc:InvoiceTypeCode>")
                .contains("<cbc:ID>B001-1</cbc:ID>").contains("<cbc:IssueTime>10:30:00</cbc:IssueTime>")
                .contains("Orégano &amp; tomillo").contains("UNO CON 00/100 SOLES")
                .contains("<cbc:ID schemeID=\"1\">00000000</cbc:ID>").contains(">9997<")
                .doesNotContain("PaymentTerms");
    }

    @Test
    void si_sunat_acepta_guarda_la_constancia_el_xml_y_el_valor_resumen() throws Exception {
        respuesta = "<soap-env:Envelope><soap-env:Body><br:sendBillResponse><applicationResponse>"
                + cdrComprimido("0", "La Boleta numero B001-1, ha sido aceptada")
                + "</applicationResponse></br:sendBillResponse></soap-env:Body></soap-env:Envelope>";

        ResultadoEmision r = adaptador(null).emitir(boleta("B001", 1, LocalDate.of(2026, 12, 3)));

        assertThat(r.estado()).isEqualTo(EstadoComprobante.ACEPTADO);
        assertThat(r.mensajeSunat()).isEqualTo("La Boleta numero B001-1, ha sido aceptada");
        assertThat(r.valorResumen()).isNotBlank();
        assertThat(r.xmlFirmado()).contains("<ds:Signature").contains(r.valorResumen());
        assertThat(r.cdrXml()).contains("<cbc:ResponseCode>0</cbc:ResponseCode>");
        assertThat(recibido).contains("<wsse:Username>20000000001MODDATOS</wsse:Username>")
                .contains("<fileName>20000000001-03-B001-1.zip</fileName>");
        assertThat(xmlEnviado()).isEqualTo(r.xmlFirmado());
    }

    @Test
    void con_observaciones_queda_observado() throws Exception {
        respuesta = "<x><applicationResponse>" + cdrComprimido("4252", "Observación")
                + "</applicationResponse></x>";
        assertThat(adaptador(null).emitir(boleta("B001", 1, LocalDate.of(2026, 12, 3))).estado())
                .isEqualTo(EstadoComprobante.OBSERVADO);
    }

    @Test
    void un_rechazo_queda_rechazado_y_un_error_de_sistema_se_reintenta() throws Exception {
        estado = 500;
        respuesta = falla("2017", "El numero de documento de identidad del receptor debe ser RUC");
        ResultadoEmision r = adaptador(null).emitir(boleta("B001", 1, LocalDate.of(2026, 12, 3)));
        assertThat(r.estado()).isEqualTo(EstadoComprobante.RECHAZADO);
        assertThat(r.mensajeSunat()).startsWith("2017 - El numero");
        assertThat(r.xmlFirmado()).as("también se guarda lo que se envió").isNotBlank();

        for (String sistema : new String[] {falla("0109", "El sistema no puede responder"), "<html>caido</html>"}) {
            respuesta = sistema;
            assertThatThrownBy(() -> adaptador(null).emitir(boleta("B001", 1, LocalDate.of(2026, 12, 3))))
                    .isInstanceOf(ServicioExternoNoDisponibleException.class);
        }
    }

    @Test
    void si_ya_estaba_registrado_se_consulta_y_en_beta_queda_pendiente() throws Exception {
        estado = 500;
        respuesta = falla("1033", "El comprobante fue registrado previamente");
        ResultadoEmision r = adaptador(null).emitir(boleta("B001", 1, LocalDate.of(2026, 12, 3)));
        assertThat(r.estado()).isEqualTo(EstadoComprobante.PENDIENTE);

        estado = 200;
        respuesta = "<x><content>" + cdrComprimido("0", "Aceptada") + "</content></x>";
        assertThat(adaptador("si").consultar(TipoComprobante.BOLETA, "B001", 1).estado())
                .isEqualTo(EstadoComprobante.ACEPTADO);
        assertThat(recibido).contains("<rucComprobante>20000000001</rucComprobante>")
                .contains("<tipoComprobante>03</tipoComprobante>");
    }

    @Test
    void un_certificado_con_clave_equivocada_no_arranca() {
        assertThatThrownBy(() -> FirmaXmlSunat.desde(certificado(), "otra"))
                .isInstanceOf(IllegalStateException.class).hasMessageNotContaining("otra");
    }

    /**
     * Prueba real contra el ambiente BETA de SUNAT (sin validez tributaria). No corre con las demás: se activa con
     * -Dsunat.beta=si y deja el PDF en target/boleta-beta.pdf.
     */
    @Test
    @EnabledIfSystemProperty(named = "sunat.beta", matches = "si")
    void boleta_real_en_el_ambiente_beta_de_sunat() throws Exception {
        Clock ahora = Clock.systemUTC();
        LocalDate hoy = LocalDate.now(ahora.withZone(java.time.ZoneId.of("America/Lima")));
        // Número distinto en cada corrida para no chocar con «registrado previamente».
        int numero = (int) (System.currentTimeMillis() / 1000 % 9_000_000) + 1;
        SunatDirectoAdapter beta = new SunatDirectoAdapter(ClienteHttp.porDefecto(),
                "https://e-beta.sunat.gob.pe/ol-ti-itcpfegem-beta/billService", "", EMISOR, "MODDATOS", "moddatos",
                certificado(), "prueba123", ahora);
        DatosComprobante datos = boleta("B001", numero, hoy);

        ResultadoEmision r = beta.emitir(datos);
        System.out.println("SUNAT BETA: " + r.estado() + " - " + r.mensajeSunat());
        assertThat(r.estado()).isIn(EstadoComprobante.ACEPTADO, EstadoComprobante.OBSERVADO);

        Comprobante comprobante = Comprobante.nuevo(1L, TipoComprobante.BOLETA, "B001", numero, hoy, Instant.now())
                .conResultado(r, Instant.now());
        byte[] pdf = new ComprobantePdf(EMISOR,
                "Emitido en el ambiente de pruebas (beta) de SUNAT: no tiene validez tributaria.")
                .pdf(new ComprobanteImpreso(comprobante, datos));
        Files.write(Path.of("target", "boleta-beta.pdf"), pdf);
        Files.writeString(Path.of("target", "boleta-beta.xml"), r.xmlFirmado());
        Files.writeString(Path.of("target", "boleta-beta-cdr.xml"), r.cdrXml());
    }
}
