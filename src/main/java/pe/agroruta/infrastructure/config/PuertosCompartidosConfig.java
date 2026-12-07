package pe.agroruta.infrastructure.config;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import pe.agroruta.domain.port.out.*;
import pe.agroruta.domain.port.out.BoletaSunatRepositoryPort;
import pe.agroruta.infrastructure.adapter.out.cache.MemoriaConExpiracion;
import pe.agroruta.infrastructure.adapter.out.cache.PreciosDestinoPortConCache;
import pe.agroruta.infrastructure.adapter.out.cache.TarifaPortConCache;
import pe.agroruta.infrastructure.adapter.out.persistence.DestinoJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.TarifaManualJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.BaseNegocioAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.CobroPedidoJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.CompradorJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.BoletaSunatJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.CredencialHuellaJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.seguridad.DesafiosHuellaEnMemoria;
import pe.agroruta.infrastructure.adapter.out.seguridad.DibujoCaptchaPng;
import pe.agroruta.infrastructure.adapter.out.seguridad.RetosCaptchaSellados;
import pe.agroruta.infrastructure.adapter.out.persistence.ComprobanteJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.ConstanciaConsentimientoJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.CondicionesDestinoJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.CorrelativoJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.DatosFiscalesJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.EjecutorPorNegocioTenant;
import pe.agroruta.infrastructure.adapter.out.persistence.EnlaceEnvioJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.EnvioJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.EquipoJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.LiquidacionJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.LoteJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.NombresRegistradosJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.NegocioJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.NotificacionJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.PagoJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.PanelJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.PedidoJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.RecuperacionClaveJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.ReporteJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.RevisionJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.RutaJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.SeguimientoJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.SesionUsuarioJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.TransaccionSpringAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.TransporteJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.VigenciaTransporteJdbcAdapter;
import pe.agroruta.domain.port.out.VigenciaTransportePort;
import pe.agroruta.infrastructure.adapter.out.persistence.UsuarioJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.persistence.VerificacionSesionJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.seguridad.CifradoAesAdapter;
import pe.agroruta.infrastructure.adapter.out.seguridad.GeneradorTokenSeguro;
import pe.agroruta.infrastructure.adapter.out.seguridad.HashClaveBcrypt;

/**
 * Puertos de salida que usan varios modulos: aqui se crea cada adaptador, una sola vez, con new. Los demas
 * *Config reciben estos puertos y arman sus servicios. Ningun adaptador lleva @Component.
 * Aqui tambien se ve el Decorator de la cache: TarifaPortConCache envuelve a TarifaManualJdbcAdapter.
 */
@Configuration
public class PuertosCompartidosConfig {

    @Bean
    Clock reloj() {
        return Clock.system(ZoneId.of("America/Lima"));
    }

    @Bean
    BaseNegocioPort baseNegocioPort(@Qualifier("plataformaJdbc") JdbcTemplate plataformaJdbc, NombresBd nombres,
            @Value("${agroruta.bd.usuario}") String usuario, @Value("${agroruta.bd.clave}") String clave) {
        return new BaseNegocioAdapter(plataformaJdbc, nombres, usuario, clave);
    }

    @Bean
    CorrelativoPort correlativoPort(@Qualifier("plataformaJdbc") JdbcTemplate plataformaJdbc) {
        return new CorrelativoJdbcAdapter(plataformaJdbc);
    }

    @Bean
    DatosFiscalesPort datosFiscalesPort(@Qualifier("plataformaJdbc") JdbcTemplate plataformaJdbc) {
        return new DatosFiscalesJdbcAdapter(plataformaJdbc);
    }

    @Bean
    EnlaceEnvioRepositoryPort enlaceEnvioRepositoryPort(@Qualifier("plataformaJdbc") JdbcTemplate plataformaJdbc) {
        return new EnlaceEnvioJdbcAdapter(plataformaJdbc);
    }

    @Bean
    NegocioRepositoryPort negocioRepositoryPort(@Qualifier("plataformaJdbc") JdbcTemplate plataformaJdbc) {
        return new NegocioJdbcAdapter(plataformaJdbc);
    }

    @Bean
    UsuarioRepositoryPort usuarioRepositoryPort(@Qualifier("plataformaJdbc") JdbcTemplate plataformaJdbc, @Qualifier("negociosDataSource") DataSource negocios) {
        return new UsuarioJdbcAdapter(plataformaJdbc, negocios);
    }

    @Bean
    LoteRepositoryPort loteRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios,
            @Qualifier("transaccionesNegocios") PlatformTransactionManager transacciones) {
        return new LoteJdbcAdapter(negocios, transacciones);
    }

    @Bean
    NombresRegistradosPort nombresRegistradosPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new NombresRegistradosJdbcAdapter(negocios);
    }

    @Bean
    TransaccionPort transaccionPort(@Qualifier("transaccionesNegocios") PlatformTransactionManager transacciones) {
        return new TransaccionSpringAdapter(transacciones);
    }

    @Bean
    EjecutorPorNegocioPort ejecutorPorNegocioPort() {
        return new EjecutorPorNegocioTenant();
    }

    @Bean
    CobroPedidoPort cobroPedidoPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new CobroPedidoJdbcAdapter(negocios);
    }

    @Bean
    CompradorRepositoryPort compradorRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new CompradorJdbcAdapter(negocios);
    }

    @Bean
    ConstanciaConsentimientoPort constanciaConsentimientoPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new ConstanciaConsentimientoJdbcAdapter(negocios);
    }

    @Bean
    BoletaSunatRepositoryPort boletaSunatRepositoryPort(
            @Qualifier("negociosDataSource") DataSource negocios) {
        return new BoletaSunatJdbcAdapter(negocios);
    }

    @Bean
    ComprobanteRepositoryPort comprobanteRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new ComprobanteJdbcAdapter(negocios);
    }

    @Bean
    CondicionesDestinoPort condicionesDestinoPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new CondicionesDestinoJdbcAdapter(negocios);
    }

    @Bean
    EnvioRepositoryPort envioRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new EnvioJdbcAdapter(negocios);
    }

    @Bean
    EquipoRepositoryPort equipoRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new EquipoJdbcAdapter(negocios);
    }

    @Bean
    LiquidacionRepositoryPort liquidacionRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new LiquidacionJdbcAdapter(negocios);
    }

    @Bean
    NotificacionRepositoryPort notificacionRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new NotificacionJdbcAdapter(negocios);
    }

    @Bean
    PagoRepositoryPort pagoRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new PagoJdbcAdapter(negocios);
    }

    @Bean
    PanelRepositoryPort panelRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new PanelJdbcAdapter(negocios);
    }

    @Bean
    PedidoRepositoryPort pedidoRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new PedidoJdbcAdapter(negocios);
    }

    @Bean
    RecuperacionClavePort recuperacionClavePort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new RecuperacionClaveJdbcAdapter(negocios);
    }

    @Bean
    ReporteRepositoryPort reporteRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new ReporteJdbcAdapter(negocios);
    }

    @Bean
    RevisionRepositoryPort revisionRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new RevisionJdbcAdapter(negocios);
    }

    @Bean
    RutaRepositoryPort rutaRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new RutaJdbcAdapter(negocios);
    }

    @Bean
    SeguimientoRepositoryPort seguimientoRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new SeguimientoJdbcAdapter(negocios);
    }

    @Bean
    SesionUsuarioPort sesionUsuarioPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new SesionUsuarioJdbcAdapter(negocios);
    }

    @Bean
    TransporteRepositoryPort transporteRepositoryPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new TransporteJdbcAdapter(negocios);
    }

    @Bean
    VigenciaTransportePort vigenciaTransportePort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new VigenciaTransporteJdbcAdapter(negocios);
    }

    @Bean
    VerificacionSesionPort verificacionSesionPort(@Qualifier("negociosDataSource") DataSource negocios) {
        return new VerificacionSesionJdbcAdapter(negocios);
    }

    @Bean
    CifradoPort cifradoPort(@Value("${agroruta.jwt.secreto}") String secreto) {
        return new CifradoAesAdapter(secreto);
    }

    @Bean
    CredencialHuellaRepositoryPort credencialHuellaRepositoryPort(
            @Qualifier("negociosDataSource") DataSource negocios) {
        return new CredencialHuellaJdbcAdapter(negocios);
    }

    @Bean
    DesafioHuellaPort desafioHuellaPort() {
        return new DesafiosHuellaEnMemoria();
    }

    @Bean
    RetoCaptchaPort retoCaptchaPort(@Value("${agroruta.jwt.secreto}") String secreto) {
        // Clave propia del captcha, distinta de la de los enlaces aunque salga del mismo secreto.
        return new RetosCaptchaSellados(new CifradoAesAdapter(secreto + "|captcha"));
    }

    @Bean
    DibujoCaptchaPort dibujoCaptchaPort() {
        return new DibujoCaptchaPng(new SecureRandom());
    }

    @Bean
    GeneradorTokenPort generadorTokenPort() {
        return new GeneradorTokenSeguro();
    }

    @Bean
    HashClavePort hashClavePort() {
        return new HashClaveBcrypt();
    }

    // ---- Destinos: un mismo adaptador cumple tres puertos; los precios van envueltos en la cache ----

    @Bean
    DestinoJdbcAdapter destinoJdbcAdapter(@Qualifier("negociosDataSource") DataSource negocios) {
        return new DestinoJdbcAdapter(negocios);
    }

    // ---- Decorator de la cache (el servicio recibe el decorado, no el adaptador de la base) ----

    @Bean
    MemoriaConExpiracion memoriaDeTarifas(Clock reloj, @Value("${agroruta.cache.tarifas-segundos:300}") int segundos) {
        return new MemoriaConExpiracion(Duration.ofSeconds(segundos), reloj);
    }

    @Bean
    TarifaPort tarifaPort(@Qualifier("negociosDataSource") DataSource negocios, MemoriaConExpiracion memoria) {
        return new TarifaPortConCache(new TarifaManualJdbcAdapter(negocios), memoria);
    }

    /** @Primary porque DestinoJdbcAdapter tambien es un PreciosDestinoPort (sin cache) y el servicio debe recibir este. */
    @Bean
    @Primary
    PreciosDestinoPort preciosDestinoPort(DestinoJdbcAdapter destino, MemoriaConExpiracion memoria) {
        return new PreciosDestinoPortConCache(destino, memoria);
    }
}
