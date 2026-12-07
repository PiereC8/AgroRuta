package pe.agroruta.infrastructure.config;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import pe.agroruta.domain.model.SeriesComprobante;
import pe.agroruta.domain.port.out.ComprobantePort;
import pe.agroruta.domain.port.out.EnvioCorreoPort;
import pe.agroruta.domain.port.out.PagoPort;
import pe.agroruta.domain.port.out.RepresentacionComprobantePort;
import pe.agroruta.domain.port.out.DatosFiscalesPort;
import pe.agroruta.domain.port.out.VerificadorHuellaPort;
import pe.agroruta.infrastructure.adapter.out.comprobante.ComprobantePdf;
import pe.agroruta.infrastructure.adapter.out.comprobante.ComprobantePorNegocio;
import pe.agroruta.infrastructure.adapter.out.comprobante.EmisorPorNegocio;
import pe.agroruta.infrastructure.adapter.out.comprobante.ComprobanteSimulado;
import pe.agroruta.infrastructure.adapter.out.comprobante.DatosEmisor;
import pe.agroruta.infrastructure.adapter.out.comprobante.SunatDirectoAdapter;
import pe.agroruta.infrastructure.adapter.out.correo.CorreoBrevoAdapter;
import pe.agroruta.infrastructure.adapter.out.correo.CorreoSimuladoAdapter;
import pe.agroruta.infrastructure.adapter.out.correo.CorreoSmtpAdapter;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;
import pe.agroruta.infrastructure.adapter.in.web.FirmaWebhook;
import pe.agroruta.infrastructure.adapter.out.pago.MercadoPagoPagoAdapter;
import pe.agroruta.infrastructure.adapter.out.pago.PasarelaSimulada;
import pe.agroruta.infrastructure.adapter.out.resiliencia.ComprobantePortConDisyuntor;
import pe.agroruta.infrastructure.adapter.out.resiliencia.Disyuntor;
import pe.agroruta.infrastructure.adapter.out.resiliencia.PagoPortConDisyuntor;
import pe.agroruta.infrastructure.adapter.out.seguridad.VerificadorHuellaWebauthn4j;

/**
 * Elige el proveedor real si hay credenciales y el simulador si no. Así el sistema funciona sin cuentas
 * y pasar a la pasarela real es solo poner las llaves en el .env.
 */
@Configuration
public class ProveedoresExternosConfig {

    private static final Logger REGISTRO = LoggerFactory.getLogger(ProveedoresExternosConfig.class);

    @Bean
    ClienteHttp clienteHttp() {
        return ClienteHttp.porDefecto();
    }

    @Bean
    ConfiguracionPasarela configuracionPasarela(
            @Value("${agroruta.pagos.mercadopago.token-acceso}") String tokenAcceso,
            @Value("${agroruta.pagos.mercadopago.llave-publica}") String llavePublica) {
        if (tokenAcceso.isBlank() || llavePublica.isBlank()) {
            return new ConfiguracionPasarela(ConfiguracionPasarela.SIMULADO, null);
        }
        return new ConfiguracionPasarela(ConfiguracionPasarela.MERCADOPAGO, llavePublica);
    }

    /** Clave secreta de los webhooks de Mercado Pago (Tus integraciones > Webhooks). Vacía: no se exige firma. */
    @Bean
    FirmaWebhook firmaWebhook(ConfiguracionPasarela configuracion,
                              @Value("${agroruta.pagos.mercadopago.clave-webhook:}") String claveWebhook) {
        FirmaWebhook firma = new FirmaWebhook(claveWebhook);
        if (ConfiguracionPasarela.MERCADOPAGO.equals(configuracion.modo()) && !firma.activa()) {
            REGISTRO.warn("Webhook de Mercado Pago SIN firma: define MERCADOPAGO_CLAVE_WEBHOOK antes de cobrar de verdad");
        }
        return firma;
    }

    @Bean
    PagoPort pagoPort(ConfiguracionPasarela configuracion, ClienteHttp http, Clock reloj,
                      @Value("${agroruta.pagos.mercadopago.token-acceso}") String tokenAcceso,
                      @Value("${agroruta.pagos.mercadopago.url-base}") String urlBase,
                      @Value("${agroruta.resiliencia.fallos-para-abrir:5}") int fallosParaAbrir,
                      @Value("${agroruta.resiliencia.pausa-segundos:30}") int pausaSegundos) {
        if (ConfiguracionPasarela.MERCADOPAGO.equals(configuracion.modo())) {
            REGISTRO.info("Pasarela de pago: Mercado Pago ({})", urlBase);
            return new PagoPortConDisyuntor(new MercadoPagoPagoAdapter(http, urlBase, tokenAcceso),
                    new Disyuntor("La pasarela de pago", fallosParaAbrir, Duration.ofSeconds(pausaSegundos), reloj));
        }
        REGISTRO.warn("Pasarela de pago: SIMULADOR (no hay credenciales de Mercado Pago en el .env)");
        return new PasarelaSimulada();
    }

    /**
     * Con COMPROBANTES_PROVEEDOR=facturaciondirecta los comprobantes van al ambiente beta de SUNAT por esa API (sin
     * validez tributaria); si no, se simulan. Para producción haría falta RUC, usuario SOL secundario y certificado.
     */
    @Bean
    DatosEmisor datosEmisor(@Value("${agroruta.comprobantes.emisor.ruc}") String ruc,
                            @Value("${agroruta.comprobantes.emisor.razon-social}") String razonSocial,
                            @Value("${agroruta.comprobantes.emisor.nombre-comercial}") String nombreComercial,
                            @Value("${agroruta.comprobantes.emisor.domicilio-fiscal}") String domicilio,
                            @Value("${agroruta.comprobantes.emisor.ubigeo}") String ubigeo,
                            @Value("${agroruta.comprobantes.emisor.distrito}") String distrito,
                            @Value("${agroruta.comprobantes.emisor.provincia}") String provincia,
                            @Value("${agroruta.comprobantes.emisor.departamento}") String departamento) {
        return new DatosEmisor(ruc, razonSocial, nombreComercial, domicilio, ubigeo, distrito, provincia, departamento);
    }

    /** El emisor del negocio en curso; las variables EMISOR_* quedan como respaldo. */
    @Bean
    EmisorPorNegocio emisorPorNegocio(DatosFiscalesPort datosFiscales, DatosEmisor emisor) {
        return new EmisorPorNegocio(datosFiscales, emisor);
    }

    /** Envío directo a SUNAT (COMPROBANTES_PROVEEDOR=sunat). Las claves y el certificado salen solo del .env. */
    @Bean
    ConfiguracionSunat configuracionSunat(
            @Value("${agroruta.comprobantes.sunat.url-envio}") String urlEnvio,
            @Value("${agroruta.comprobantes.sunat.url-consulta:}") String urlConsulta,
            @Value("${agroruta.comprobantes.sunat.usuario}") String usuario,
            @Value("${agroruta.comprobantes.sunat.clave}") String clave,
            @Value("${agroruta.comprobantes.sunat.certificado:}") String certificadoBase64,
            @Value("${agroruta.comprobantes.sunat.certificado-ruta:}") String certificadoRuta,
            @Value("${agroruta.comprobantes.sunat.certificado-clave:}") String certificadoClave) {
        return new ConfiguracionSunat(urlEnvio, urlConsulta, usuario, clave, certificadoBase64, certificadoRuta,
                certificadoClave);
    }

    @Bean
    ComprobantePort comprobantePort(ClienteHttp http, Clock reloj, DatosEmisor emisor, EmisorPorNegocio emisores,
                                    ConfiguracionSunat sunat,
                                    @Value("${agroruta.comprobantes.proveedor}") String proveedor,
                                    @Value("${agroruta.comprobantes.facturaciondirecta.url-base}") String urlBase,
                                    @Value("${agroruta.resiliencia.fallos-para-abrir:5}") int fallosParaAbrir,
                                    @Value("${agroruta.resiliencia.pausa-segundos:30}") int pausaSegundos) {
        if (usaSunatDirecto(proveedor)) {
            // El certificado se lee una sola vez al arrancar: si falta o la clave está mal, la app no arranca.
            byte[] certificado = sunat.certificado();
            REGISTRO.info("Comprobantes: directo a SUNAT {} ({})", sunat.esBeta() ? "BETA" : "PRODUCCIÓN",
                    sunat.urlEnvio());
            return new ComprobantePortConDisyuntor(new ComprobantePorNegocio(emisores,
                    datos -> new SunatDirectoAdapter(http, sunat.urlEnvio(), sunat.urlConsulta(), datos,
                            sunat.usuario(), sunat.clave(), certificado, sunat.certificadoClave(), reloj)),
                    new Disyuntor("SUNAT", fallosParaAbrir, Duration.ofSeconds(pausaSegundos), reloj));
        }
        if (usaSunatBeta(proveedor)) {
            REGISTRO.info("Comprobantes: SUNAT BETA por facturaciondirecta.com (RUC de respaldo {})", emisor.ruc());
            return new ComprobantePortConDisyuntor(new ComprobantePorNegocio(http, urlBase, emisores, reloj),
                    new Disyuntor("El proveedor de comprobantes", fallosParaAbrir, Duration.ofSeconds(pausaSegundos),
                            reloj));
        }
        REGISTRO.warn("Comprobantes: SIMULADOR (COMPROBANTES_PROVEEDOR no es sunat ni facturaciondirecta)");
        return new ComprobanteSimulado();
    }

    @Bean
    RepresentacionComprobantePort representacionComprobantePort(EmisorPorNegocio emisores, ConfiguracionSunat sunat,
            @Value("${agroruta.comprobantes.proveedor}") String proveedor) {
        // En producción (directo a SUNAT) no se pone aviso: el comprobante sí tiene validez.
        String aviso = usaSunatDirecto(proveedor) && !sunat.esBeta() ? null
                : usaSunatBeta(proveedor) || usaSunatDirecto(proveedor)
                ? "Emitido en el ambiente de pruebas (beta) de SUNAT: no tiene validez tributaria."
                : "Comprobante simulado para demostración: no fue enviado a SUNAT y no tiene validez tributaria.";
        return impreso -> new ComprobantePdf(emisores.get(), aviso).pdf(impreso);
    }

    private static boolean usaSunatDirecto(String proveedor) {
        return "sunat".equalsIgnoreCase(proveedor.trim());
    }

    private static boolean usaSunatBeta(String proveedor) {
        return "facturaciondirecta".equalsIgnoreCase(proveedor.trim());
    }

    @Bean
    SeriesComprobante seriesComprobante(@Value("${agroruta.comprobantes.serie-boleta}") String boleta,
                                        @Value("${agroruta.comprobantes.serie-factura}") String factura) {
        return new SeriesComprobante(boleta, factura);
    }

    @Bean
    EnvioCorreoPort envioCorreoPort(@Value("${agroruta.correo.servidor}") String servidor,
                                    @Value("${agroruta.correo.puerto}") int puerto,
                                    @Value("${agroruta.correo.usuario}") String usuario,
                                    @Value("${agroruta.correo.clave}") String clave,
                                    @Value("${agroruta.correo.remitente}") String remitente,
                                    @Value("${agroruta.correo.brevo.clave-api:}") String claveBrevo,
                                    @Value("${agroruta.correo.brevo.url-base:https://api.brevo.com}") String urlBrevo,
                                    ClienteHttp http) {
        if (!claveBrevo.isBlank()) {
            String desde = remitente.isBlank() ? usuario : remitente;
            if (desde.isBlank()) {
                throw new IllegalStateException("Con Brevo hay que indicar CORREO_REMITENTE (verificado en Brevo)");
            }
            REGISTRO.info("Correo: API de Brevo, remitente {}", desde);
            return new CorreoBrevoAdapter(http, urlBrevo, claveBrevo, desde);
        }
        if (usuario.isBlank() || clave.isBlank()) {
            REGISTRO.warn("Correo: SIMULADOR (no hay usuario y clave de aplicación del correo en el .env)");
            return new CorreoSimuladoAdapter();
        }
        JavaMailSenderImpl envio = new JavaMailSenderImpl();
        envio.setHost(servidor);
        envio.setPort(puerto);
        envio.setUsername(usuario);
        envio.setPassword(clave);
        envio.setDefaultEncoding("UTF-8");
        Properties propiedades = envio.getJavaMailProperties();
        propiedades.put("mail.smtp.auth", "true");
        propiedades.put("mail.smtp.starttls.enable", "true");
        propiedades.put("mail.smtp.connectiontimeout", "10000");
        propiedades.put("mail.smtp.timeout", "10000");
        propiedades.put("mail.smtp.writetimeout", "10000");
        REGISTRO.info("Correo: SMTP en {}:{}", servidor, puerto);
        return new CorreoSmtpAdapter(envio, remitente.isBlank() ? usuario : remitente);
    }

    /**
     * Entrar con huella. Los orígenes son las direcciones donde se abren las páginas; si no se indican, se usa la
     * dirección pública del sitio. El dominio de las huellas sale del primero.
     */
    @Bean
    VerificadorHuellaPort verificadorHuellaPort(@Value("${agroruta.huella.origenes}") List<String> origenes) {
        List<String> limpios = origenes.stream().map(String::strip).filter(o -> !o.isEmpty())
                .map(ProveedoresExternosConfig::origen).toList();
        if (limpios.isEmpty()) {
            limpios = List.of("http://localhost:8080");
        }
        VerificadorHuellaWebauthn4j verificador = new VerificadorHuellaWebauthn4j(limpios);
        REGISTRO.info("Huella: dominio {}, orígenes {}", verificador.dominio(), limpios);
        return verificador;
    }

    /** Solo esquema, dominio y puerto: «https://agroruta.vercel.app/login.html» queda «https://agroruta.vercel.app». */
    static String origen(String direccion) {
        URI uri = URI.create(direccion);
        return uri.getScheme() + "://" + uri.getHost() + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
    }
}
