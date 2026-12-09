package pe.agroruta.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

import com.zaxxer.hikari.HikariDataSource;

import pe.agroruta.domain.model.Aviso;
import pe.agroruta.domain.model.ResultadoCobro;
import pe.agroruta.domain.model.Pago;
import pe.agroruta.domain.model.Liquidacion;
import pe.agroruta.domain.model.BoletaSunat;
import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.model.Comprador;
import pe.agroruta.domain.model.ConstanciaConductor;
import pe.agroruta.domain.model.MedioConsentimiento;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.DestinoVenta;
import pe.agroruta.domain.model.Dinero;
import pe.agroruta.domain.model.Envio;
import pe.agroruta.domain.model.EstadoEnvio;
import pe.agroruta.domain.model.EstadoLote;
import pe.agroruta.domain.model.EstadoPedido;
import pe.agroruta.domain.model.EventoLote;
import pe.agroruta.domain.model.Lote;
import pe.agroruta.domain.model.MiembroEquipo;
import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.model.Notificacion;
import pe.agroruta.domain.model.Pedido;
import pe.agroruta.domain.model.Plan;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.model.TipoAviso;
import pe.agroruta.domain.model.TipoComprador;
import pe.agroruta.domain.model.TipoEventoLote;
import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.AvisoTelegram;
import pe.agroruta.domain.model.ConexionTelegram;
import pe.agroruta.domain.model.TipoVia;
import pe.agroruta.domain.model.Usuario;
import pe.agroruta.domain.model.ViaBloqueada;
import pe.agroruta.domain.model.Vehiculo;
import pe.agroruta.infrastructure.config.NombresBd;
import pe.agroruta.infrastructure.config.TenantContext;
import pe.agroruta.infrastructure.config.TenantRoutingDataSource;

/**
 * Prueba los adaptadores JDBC contra un MySQL de verdad, con las mismas migraciones de Flyway que producción.
 * Solo corre si existe PRUEBAS_MYSQL_URL (GitHub Actions levanta un MySQL para esto); en una PC sin esa variable
 * se salta. Usa bases propias con sufijo _ci, nunca las de desarrollo ni las de producción.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "PRUEBAS_MYSQL_URL", matches = ".+")
class PersistenciaMysqlTest {

    private static final String NEGOCIO = "prueba_ci";
    private static final Instant AHORA = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private static final LocalDate HOY = LocalDate.of(2026, 12, 1);

    private HikariDataSource plataforma;
    private TenantRoutingDataSource negocios;
    private JdbcTemplate plataformaJdbc;

    @BeforeAll
    void prepararBases() {
        String url = System.getenv("PRUEBAS_MYSQL_URL");
        String usuario = System.getenv().getOrDefault("PRUEBAS_MYSQL_USUARIO", "root");
        String clave = System.getenv().getOrDefault("PRUEBAS_MYSQL_CLAVE", "");
        NombresBd nombres = new NombresBd(url.replace("/?", "/agroruta_plataforma_ci?"), "agroruta_", "_ci");

        plataforma = new HikariDataSource();
        plataforma.setJdbcUrl(url.replace("/?", "/agroruta_plataforma_ci?") + "&createDatabaseIfNotExist=true");
        plataforma.setUsername(usuario);
        plataforma.setPassword(clave);
        Flyway.configure().dataSource(plataforma).locations("classpath:db/migration/plataforma").load().migrate();
        plataformaJdbc = new JdbcTemplate(plataforma);

        negocios = new TenantRoutingDataSource(identificador -> {
            HikariDataSource pool = new HikariDataSource();
            pool.setJdbcUrl(nombres.urlDeIdentificador(identificador));
            pool.setUsername(usuario);
            pool.setPassword(clave);
            pool.setMaximumPoolSize(3);
            return pool;
        });
        negocios.afterPropertiesSet();

        new BaseNegocioAdapter(plataformaJdbc, nombres, usuario, clave).crearYMigrar(NEGOCIO);
        NegocioJdbcAdapter registro = new NegocioJdbcAdapter(plataformaJdbc);
        if (!registro.existePorIdentificador(NEGOCIO)) {
            registro.guardar(Negocio.nuevo(NEGOCIO, "Negocio de prueba", Plan.CHACRA));
        }
    }

    @AfterAll
    void cerrar() throws Exception {
        negocios.destroy();
        plataforma.close();
    }

    @BeforeEach
    void entrarAlNegocio() {
        TenantContext.fijar(NEGOCIO);
    }

    @AfterEach
    void salirDelNegocio() {
        TenantContext.limpiar();
    }

    /** Números distintos en cada llamada, con la cantidad exacta de cifras (DNI, RUC y placas tienen formato). */
    private static String cifras(int cantidad) {
        long limite = (long) Math.pow(10, cantidad);
        return String.format("%0" + cantidad + "d", Math.floorMod(System.nanoTime(), limite));
    }

    private DataSource bd() {
        return negocios;
    }

    private Lote nuevoLote(LoteJdbcAdapter lotes, String producto) {
        Lote lote = Lote.nuevo(producto, new BigDecimal("1200.500"), HOY, "Chacra Sur", "dueno", AHORA, HOY);
        return lotes.guardarNuevo(lote, new EventoLote(TipoEventoLote.REGISTRO, "Registro", "dueno", AHORA));
    }

    private Pedido nuevoPedido(Lote lote, Long idComprador, Long idDestino) {
        return new PedidoJdbcAdapter(bd()).guardarNuevo(
                Pedido.nuevo(idComprador, lote, idDestino, Dinero.de("2.50"), "dueno", AHORA));
    }

    private Comprador nuevoComprador(String documento) {
        return new CompradorJdbcAdapter(bd()).guardar(
                Comprador.nuevo("Mercado Grau", TipoComprador.MERCADO, documento, "952000111", "Tacna"));
    }

    private DestinoVenta nuevoDestino(String nombre) {
        return new DestinoJdbcAdapter(bd()).guardar(DestinoVenta.nuevo(nombre, "Tacna", true));
    }

    @Test
    void el_negocio_queda_registrado_en_la_plataforma() {
        NegocioJdbcAdapter registro = new NegocioJdbcAdapter(plataformaJdbc);

        assertThat(registro.existePorIdentificador(NEGOCIO)).isTrue();
        assertThat(registro.buscarActivoPorIdentificador(NEGOCIO)).isPresent();
        assertThat(registro.listarActivos()).extracting(Negocio::identificadorNegocio).contains(NEGOCIO);
    }

    @Test
    void guarda_un_lote_con_su_historial_y_cambia_de_estado() {
        LoteJdbcAdapter lotes = new LoteJdbcAdapter(bd(), new DataSourceTransactionManager(bd()));

        Lote guardado = nuevoLote(lotes, "Palta");
        lotes.actualizarEstado(guardado.idLote(), EstadoLote.RESERVADO,
                new EventoLote(TipoEventoLote.RESERVA, "Reservado", "dueno", AHORA));

        Lote leido = lotes.buscarPorId(guardado.idLote()).orElseThrow();
        assertThat(leido.productoLote()).isEqualTo("Palta");
        assertThat(leido.cantidadKg()).isEqualByComparingTo("1200.5");
        assertThat(leido.estadoLote()).isEqualTo(EstadoLote.RESERVADO);
        assertThat(lotes.buscarParaActualizar(guardado.idLote())).isPresent();
        assertThat(lotes.historial(guardado.idLote())).extracting(EventoLote::tipoEvento)
                .containsExactly(TipoEventoLote.REGISTRO, TipoEventoLote.RESERVA);
        assertThat(lotes.listar(0, 50)).extracting(Lote::idLote).contains(guardado.idLote());
        assertThat(lotes.buscarPorId(-1L)).isEmpty();
    }

    @Test
    void guarda_destinos_con_precio_coordenada_y_flete() {
        DestinoJdbcAdapter destinos = new DestinoJdbcAdapter(bd());

        DestinoVenta destino = nuevoDestino("Mercado Central " + System.nanoTime());
        destinos.guardarPrecioEsperado(destino.idDestinoVenta(), "Palta", Dinero.de("3.20"));
        destinos.guardarPrecioEsperado(destino.idDestinoVenta(), "Palta", Dinero.de("3.40"));
        destinos.guardarCoordenada(destino.idDestinoVenta(), new Coordenada(-18.0146, -70.2536));
        destinos.guardarTarifaFlete(destino.idDestinoVenta(), Dinero.de("0.15"));

        assertThat(destinos.existePorNombre(destino.nombreDestino())).isTrue();
        assertThat(destinos.buscarPorId(destino.idDestinoVenta())).isPresent();
        assertThat(destinos.listarActivos()).extracting(DestinoVenta::idDestinoVenta)
                .contains(destino.idDestinoVenta());
        assertThat(destinos.preciosEsperadosPorKg("Palta").get(destino.idDestinoVenta()).monto())
                .isEqualByComparingTo("3.40");
        assertThat(destinos.buscarCoordenada(destino.idDestinoVenta()).orElseThrow().latitud())
                .isEqualTo(-18.0146, org.assertj.core.data.Offset.offset(0.0001));
    }

    @Test
    void guarda_y_actualiza_compradores() {
        CompradorJdbcAdapter compradores = new CompradorJdbcAdapter(bd());

        Comprador comprador = nuevoComprador("2060" + cifras(7));
        compradores.actualizar(comprador.conAutorizacion(AHORA));

        assertThat(compradores.existePorDocumento(comprador.documentoComprador())).isTrue();
        assertThat(compradores.buscarPorId(comprador.idComprador()).orElseThrow().nombreComprador())
                .isEqualTo("Mercado Grau");
        assertThat(compradores.listarActivos()).extracting(Comprador::idComprador).contains(comprador.idComprador());
    }

    @Test
    void guarda_pedidos_y_cuenta_los_kg_comprometidos() {
        LoteJdbcAdapter lotes = new LoteJdbcAdapter(bd(), new DataSourceTransactionManager(bd()));
        PedidoJdbcAdapter pedidos = new PedidoJdbcAdapter(bd());
        Lote lote = nuevoLote(lotes, "Olivo");
        Comprador comprador = nuevoComprador("1040" + cifras(4));
        DestinoVenta destino = nuevoDestino("Destino pedidos " + System.nanoTime());

        Pedido pedido = nuevoPedido(lote, comprador.idComprador(), destino.idDestinoVenta());

        assertThat(pedidos.buscarPorId(pedido.idPedido()).orElseThrow().cantidadKg()).isEqualByComparingTo("1200.5");
        assertThat(pedidos.vigentesDeLote(lote.idLote())).hasSize(1);
        assertThat(pedidos.kgComprometidosPorLote(List.of(lote.idLote())).get(lote.idLote()))
                .isEqualByComparingTo("1200.5");
        assertThat(pedidos.listar(0, 50)).extracting(Pedido::idPedido).contains(pedido.idPedido());

        pedidos.actualizarEstado(pedido.idPedido(), EstadoPedido.CANCELADO);
        assertThat(pedidos.buscarPorId(pedido.idPedido()).orElseThrow().estadoPedido())
                .isEqualTo(EstadoPedido.CANCELADO);
    }

    @Test
    void guarda_transportistas_vehiculos_y_envios() {
        TransporteJdbcAdapter transporte = new TransporteJdbcAdapter(bd());
        EnvioJdbcAdapter envios = new EnvioJdbcAdapter(bd());
        LoteJdbcAdapter lotes = new LoteJdbcAdapter(bd(), new DataSourceTransactionManager(bd()));

        Transportista transportista = transporte.guardarTransportista(
                Transportista.nuevo("Juan Quispe", "952111222", "45678912"));
        transporte.actualizarTransportista(transportista);
        String placa = "Z" + cifras(2) + "-" + cifras(3);
        Vehiculo vehiculo = transporte.guardarVehiculo(
                Vehiculo.nuevo(transportista.idTransportista(), placa, new BigDecimal("5000")));

        assertThat(transporte.buscarTransportista(transportista.idTransportista())).isPresent();
        assertThat(transporte.listarTransportistas()).isNotEmpty();
        assertThat(transporte.existeVehiculoPorPlaca(placa)).isTrue();
        assertThat(transporte.buscarVehiculo(vehiculo.idVehiculo())).isPresent();
        assertThat(transporte.listarVehiculos()).extracting(Vehiculo::idVehiculo).contains(vehiculo.idVehiculo());

        Lote lote = nuevoLote(lotes, "Uva");
        Pedido pedido = nuevoPedido(lote, nuevoComprador("2070" + cifras(7)).idComprador(),
                nuevoDestino("Destino envios " + System.nanoTime()).idDestinoVenta());
        Envio envio = envios.guardarNuevo(Envio.programar(pedido, vehiculo, "operador", AHORA));
        envios.actualizar(envio.iniciarRuta(AHORA));

        assertThat(envios.buscarPorId(envio.idEnvio()).orElseThrow().estadoEnvio()).isEqualTo(EstadoEnvio.EN_RUTA);
        assertThat(envios.existeEnRutaDeLote(lote.idLote())).isTrue();
        assertThat(envios.existeActivoDeVehiculo(vehiculo.idVehiculo())).isTrue();
        assertThat(envios.listar(0, 50)).extracting(Envio::idEnvio).contains(envio.idEnvio());
        assertThat(envios.listarActivosDesde(AHORA.minus(1, ChronoUnit.DAYS))).isNotEmpty();

        envios.actualizar(envios.buscarPorId(envio.idEnvio()).orElseThrow().cancelar("Prueba"));
        envios.guardarMotivoCancelacion(envio.idEnvio(), "Prueba");
        assertThat(envios.existeActivoDeVehiculo(vehiculo.idVehiculo())).isFalse();
    }

    @Test
    void guarda_el_dni_verificado_del_conductor_y_su_constancia() {
        TransporteJdbcAdapter transporte = new TransporteJdbcAdapter(bd());
        String dni = cifras(8);

        Transportista conductor = transporte.guardarTransportista(Transportista.nuevo("Juan", null, dni)
                .conAutorizacion(AHORA).verificado("JUAN CONDORI TICONA", AHORA));
        transporte.guardarConstancia(ConstanciaConductor.otorga(conductor.idTransportista(), dni,
                MedioConsentimiento.PRESENCIAL, "ana", AHORA));

        Transportista leido = transporte.buscarTransportista(conductor.idTransportista()).orElseThrow();
        assertThat(leido.nombreTransportista()).isEqualTo("JUAN CONDORI TICONA");
        assertThat(leido.dniVerificadoEn()).isEqualTo(AHORA);
        assertThat(leido.autorizacionDatosEn()).isEqualTo(AHORA);
        assertThat(transporte.existeTransportistaPorDni(dni, null)).isTrue();
        assertThat(transporte.existeTransportistaPorDni(dni, conductor.idTransportista())).isFalse();
        assertThat(transporte.constanciasDe(conductor.idTransportista())).singleElement()
                .satisfies(c -> assertThat(c.texto()).isEqualTo(ConstanciaConductor.TEXTO_VIGENTE));

        transporte.actualizarTransportista(leido.conAutorizacion(null));
        assertThat(transporte.buscarTransportista(conductor.idTransportista()).orElseThrow().autorizacionDatosEn())
                .isNull();
    }

    @Test
    void guarda_usuarios_del_negocio_y_de_la_plataforma() {
        UsuarioJdbcAdapter usuarios = new UsuarioJdbcAdapter(plataformaJdbc, bd());
        String nombre = "dueno" + (System.nanoTime() % 1_000_000L);

        Usuario dueno = usuarios.guardar(NEGOCIO, Usuario.nuevo(nombre, "hash-1", Rol.DUENO));
        usuarios.guardar(NEGOCIO, dueno.conIntentoFallido(AHORA));
        usuarios.cambiarClave(NEGOCIO, dueno.idUsuario(), "hash-2");

        Usuario leido = usuarios.buscarPorNombre(NEGOCIO, nombre).orElseThrow();
        assertThat(leido.hashClave()).isEqualTo("hash-2");
        assertThat(leido.intentosFallidosSesion()).isEqualTo(1);
        assertThat(usuarios.existePorNombre(NEGOCIO, nombre)).isTrue();

        String admin = "admin" + (System.nanoTime() % 1_000_000L);
        usuarios.guardar(null, Usuario.nuevo(admin, "hash-admin", Rol.ADMINISTRADOR_PLATAFORMA));
        assertThat(usuarios.existePorNombre(null, admin)).isTrue();
    }

    @Test
    void guarda_usa_y_quita_la_huella_de_una_persona() {
        EquipoJdbcAdapter equipo = new EquipoJdbcAdapter(bd());
        MiembroEquipo operador = equipo.crearOperador("huella" + (System.nanoTime() % 1_000_000L), "hash", null);
        CredencialHuellaJdbcAdapter huellas = new CredencialHuellaJdbcAdapter(bd());
        String idCredencial = "cred-" + System.nanoTime();

        CredencialHuella guardada = huellas.guardar(CredencialHuella.nueva(operador.idUsuario(), idCredencial,
                "llave-publica", 2, "Laptop de prueba", AHORA));
        huellas.registrarUso(guardada.idHuella(), 3, AHORA.plusSeconds(60));

        CredencialHuella leida = huellas.buscarPorIdCredencial(idCredencial).orElseThrow();
        assertThat(leida.idUsuario()).isEqualTo(operador.idUsuario());
        assertThat(leida.llavePublica()).isEqualTo("llave-publica");
        assertThat(leida.contadorFirmas()).isEqualTo(3);
        assertThat(leida.ultimoUso()).isEqualTo(AHORA.plusSeconds(60));
        assertThat(leida.fechaRegistro()).isEqualTo(AHORA);
        assertThat(huellas.deUsuario(operador.idUsuario())).extracting(CredencialHuella::idHuella)
                .containsExactly(guardada.idHuella());
        assertThat(huellas.listar()).extracting(CredencialHuella::idHuella).contains(guardada.idHuella());

        assertThat(huellas.quitar(guardada.idHuella())).isTrue();
        assertThat(huellas.quitar(guardada.idHuella())).isFalse();
        assertThat(huellas.buscarPorIdCredencial(idCredencial)).isEmpty();
    }

    @Test
    void administra_el_equipo_del_negocio() {
        EquipoJdbcAdapter equipo = new EquipoJdbcAdapter(bd());
        String nombre = "operador" + (System.nanoTime() % 1_000_000L);

        MiembroEquipo operador = equipo.crearOperador(nombre, "hash", "operador@ejemplo.pe");
        equipo.actualizarCorreo(operador.idUsuario(), "nuevo@ejemplo.pe", true);
        equipo.restablecerClave(operador.idUsuario(), "hash-nuevo");

        assertThat(equipo.existePorNombre(nombre)).isTrue();
        assertThat(equipo.buscar(operador.idUsuario()).orElseThrow().correo()).isEqualTo("nuevo@ejemplo.pe");
        assertThat(equipo.destinatarios(Set.of(Rol.OPERADOR))).extracting(MiembroEquipo::idUsuario)
                .contains(operador.idUsuario());
        assertThat(equipo.listar()).isNotEmpty();

        equipo.actualizarActivo(operador.idUsuario(), false);
        assertThat(equipo.buscar(operador.idUsuario()).orElseThrow().activo()).isFalse();
    }

    @Test
    void encola_notificaciones_sin_repetir() {
        NotificacionJdbcAdapter notificaciones = new NotificacionJdbcAdapter(bd());
        Aviso aviso = new Aviso("prueba-" + System.nanoTime(), TipoAviso.PRUEBA, "Asunto", "Cuerpo");
        Notificacion nueva = Notificacion.nueva(aviso, "dueno@ejemplo.pe", AHORA.minus(1, ChronoUnit.MINUTES));

        assertThat(notificaciones.encolar(nueva)).isTrue();
        assertThat(notificaciones.encolar(nueva)).isFalse();

        Notificacion pendiente = notificaciones.pendientes(AHORA, 500).stream()
                .filter(n -> n.claveUnica().equals(nueva.claveUnica())).findFirst().orElseThrow();
        notificaciones.guardar(pendiente.comoEnviada(AHORA));

        assertThat(notificaciones.recientes(500)).extracting(Notificacion::claveUnica).contains(nueva.claveUnica());
        assertThat(notificaciones.contarDesde(TipoAviso.PRUEBA, AHORA.minus(1, ChronoUnit.DAYS))).isPositive();
    }

    @Test
    void guarda_la_liquidacion_el_pago_y_la_boleta_de_sunat() {
        LoteJdbcAdapter lotes = new LoteJdbcAdapter(bd(), new DataSourceTransactionManager(bd()));
        TransporteJdbcAdapter transporte = new TransporteJdbcAdapter(bd());
        LiquidacionJdbcAdapter liquidaciones = new LiquidacionJdbcAdapter(bd());
        PagoJdbcAdapter pagos = new PagoJdbcAdapter(bd());
        BoletaSunatJdbcAdapter boletas = new BoletaSunatJdbcAdapter(bd());

        Transportista transportista = transporte.guardarTransportista(Transportista.nuevo("Ana Mamani", "952333444"));
        Vehiculo vehiculo = transporte.guardarVehiculo(Vehiculo.nuevo(transportista.idTransportista(),
                "Y" + cifras(2) + "-" + cifras(3), new BigDecimal("5000")));
        Lote lote = nuevoLote(lotes, "Pera");
        Pedido pedido = nuevoPedido(lote, nuevoComprador("2080" + cifras(7)).idComprador(),
                nuevoDestino("Destino cobros " + System.nanoTime()).idDestinoVenta());
        Envio envio = new EnvioJdbcAdapter(bd()).guardarNuevo(Envio.programar(pedido, vehiculo, "operador", AHORA));

        Liquidacion liquidacion = liquidaciones.guardarNueva(Liquidacion.calcular(pedido, envio,
                new BigDecimal("1200.500"), BigDecimal.ZERO, BigDecimal.ZERO, Dinero.de("0.10"), "operador", AHORA));
        assertThat(liquidaciones.buscarPorEnvio(envio.idEnvio())).isPresent();
        assertThat(liquidaciones.buscarPorId(liquidacion.idLiquidacion())).isPresent();
        assertThat(liquidaciones.listar(0, 50)).isNotEmpty();

        Pago pago = pagos.guardarNuevo(Pago.nuevo(liquidacion, "comprador@ejemplo.pe", "clave-" + cifras(8), AHORA));
        assertThat(pagos.existePendienteDe(liquidacion.idLiquidacion())).isTrue();
        pagos.actualizar(pago.aplicar(ResultadoCobro.aprobado("cargo-" + cifras(6), "Visa", "4242", Map.of()), AHORA));
        assertThat(pagos.existeAprobadoDe(liquidacion.idLiquidacion())).isTrue();
        assertThat(pagos.ultimoDeLiquidacion(liquidacion.idLiquidacion())).isPresent();
        assertThat(pagos.buscarPorClave(pago.claveIdempotencia())).isPresent();
        assertThat(pagos.listar(0, 50)).isNotEmpty();

        byte[] pdf = {'%', 'P', 'D', 'F', '-', '1', '.', '7'};
        int numero = Integer.parseInt(cifras(6)) + 1;
        BoletaSunat boleta = boletas.guardar(BoletaSunat.registrar(pago.idPago(), "EB01", numero, HOY, pdf, "dueno",
                AHORA, HOY), pdf);

        assertThat(boleta.idBoletaSunat()).isNotNull();
        assertThat(boletas.buscarPorPago(pago.idPago())).map(BoletaSunat::numeroCompleto).contains("EB01-" + numero);
        assertThat(boletas.existeNumero("EB01", numero)).isTrue();
        assertThat(boletas.pdfDePago(pago.idPago())).contains(pdf);
        assertThat(boletas.listar()).extracting(BoletaSunat::idPago).contains(pago.idPago());
    }

    @Test
    void telegram_codigo_de_un_solo_uso_conexion_y_aviso_recibido() {
        TelegramJdbcAdapter telegram = new TelegramJdbcAdapter(plataformaJdbc);
        ConexionTelegram juan = new ConexionTelegram(NEGOCIO, 7L);
        String hash = "a".repeat(64);

        telegram.guardarCodigo(hash, juan, AHORA.plusSeconds(3600));
        assertThat(telegram.usarCodigo(hash, AHORA)).contains(juan);
        assertThat(telegram.usarCodigo(hash, AHORA)).isEmpty();
        telegram.guardarCodigo("b".repeat(64), juan, AHORA.minusSeconds(1));
        assertThat(telegram.usarCodigo("b".repeat(64), AHORA)).isEmpty();

        telegram.conectar(juan, 111L, AHORA);
        telegram.conectar(juan, 222L, AHORA);
        assertThat(telegram.chatDe(juan)).contains(222L);
        assertThat(telegram.conectados(NEGOCIO)).containsExactly(7L);

        telegram.registrarAviso(NEGOCIO, new AvisoTelegram(40L, 7L, 222L, AHORA, null));
        telegram.marcarRecibido(NEGOCIO, 40L, AHORA.plusSeconds(60));
        assertThat(telegram.aviso(NEGOCIO, 40L)).hasValueSatisfying(a ->
                assertThat(a.fechaRecibido()).isEqualTo(AHORA.plusSeconds(60)));
        // Volver a mandar el mismo envío lo deja otra vez sin «Recibido».
        telegram.registrarAviso(NEGOCIO, new AvisoTelegram(40L, 7L, 222L, AHORA.plusSeconds(120), null));
        assertThat(telegram.aviso(NEGOCIO, 40L)).hasValueSatisfying(a -> assertThat(a.fechaRecibido()).isNull());
        assertThat(telegram.avisosDesde(NEGOCIO, AHORA)).extracting(AvisoTelegram::idEnvio).containsExactly(40L);

        assertThat(telegram.desconectarChat(222L)).isEqualTo(1);
        assertThat(telegram.chatDe(juan)).isEmpty();
    }

    @Test
    void vias_bloqueadas_vigentes_retiro_y_conteo() {
        ViaBloqueadaJdbcAdapter vias = new ViaBloqueadaJdbcAdapter(plataformaJdbc);
        ViaBloqueada guardada = vias.guardar(ViaBloqueada.nueva(NEGOCIO, new Coordenada(-11.781234, -76.212345),
                TipoVia.HUAICO, "km 120", ViaBloqueada.Origen.CONDUCTOR, 9L, "Conductor del envío 9", AHORA));
        vias.guardar(ViaBloqueada.nueva(NEGOCIO, new Coordenada(-12, -76), TipoVia.OBRAS, null,
                ViaBloqueada.Origen.NEGOCIO, null, "dueno", AHORA.minus(ViaBloqueada.VIGENCIA).minusSeconds(60)));

        assertThat(guardada.idVia()).isPositive();
        assertThat(vias.vigentes(AHORA)).extracting(ViaBloqueada::idVia).contains(guardada.idVia())
                .allSatisfy(id -> assertThat(vias.buscar(id)).isPresent());
        assertThat(vias.buscar(guardada.idVia())).hasValueSatisfying(v -> {
            assertThat(v.punto().latitud()).isEqualTo(-11.781234);
            assertThat(v.tipo()).isEqualTo(TipoVia.HUAICO);
            assertThat(v.idEnvio()).isEqualTo(9L);
        });
        assertThat(vias.vigentes(AHORA)).noneMatch(v -> v.tipo() == TipoVia.OBRAS && NEGOCIO.equals(
                v.identificadorNegocio()) && v.descripcion() == null && v.fechaReporte().isBefore(AHORA));
        assertThat(vias.contarDesde(NEGOCIO, AHORA.minusSeconds(60))).isGreaterThanOrEqualTo(1);

        vias.retirar(guardada.idVia(), AHORA);
        assertThat(vias.buscar(guardada.idVia())).isEmpty();
        assertThat(vias.vigentes(AHORA)).extracting(ViaBloqueada::idVia).doesNotContain(guardada.idVia());
    }
}
