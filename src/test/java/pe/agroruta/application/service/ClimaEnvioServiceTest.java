package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.application.service.AvisosServiceTest.BandejaEnMemoria;
import pe.agroruta.application.service.DestinosServiceTest.DestinosEnMemoria;
import pe.agroruta.application.service.EquipoServiceTest.EquipoEnMemoria;
import pe.agroruta.application.service.Falsos.EnviosEnMemoria;
import pe.agroruta.application.service.Falsos.PedidosEnMemoria;
import pe.agroruta.application.service.Falsos.SeguimientoEnMemoria;
import pe.agroruta.domain.model.AvisoClima;
import pe.agroruta.domain.model.ClimaEnvio;
import pe.agroruta.domain.model.ClimaEnvio.Alcance;
import pe.agroruta.domain.model.ClimaRuta;
import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.ZonaClima;
import pe.agroruta.domain.model.PanoramaClima;
import pe.agroruta.domain.model.MapaClima;
import pe.agroruta.domain.model.Dinero;
import pe.agroruta.domain.model.Envio;
import pe.agroruta.domain.model.EstadoEnvio;
import pe.agroruta.domain.model.Lote;
import pe.agroruta.domain.model.MiembroEquipo;
import pe.agroruta.domain.model.Notificacion;
import pe.agroruta.domain.model.Pedido;
import pe.agroruta.domain.model.PoliticaAvisos;
import pe.agroruta.domain.model.Posicion;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.model.TipoAviso;
import pe.agroruta.domain.model.Trayecto;
import pe.agroruta.domain.port.out.ClimaPort;

class ClimaEnvioServiceTest {

    private static final Instant AHORA = Instant.parse("2026-12-01T15:00:00Z");
    private static final Clock RELOJ = Clock.fixed(AHORA, ZoneId.of("America/Lima"));
    private static final Coordenada TACNA = new Coordenada(-18.0146, -70.2536);
    private static final Coordenada SALIDA = new Coordenada(-17.0, -70.2536);
    private static final Coordenada MITAD = new Coordenada(-17.5, -70.2536);

    private static class ClimaFalso implements ClimaPort {
        final List<List<Coordenada>> caminos = new ArrayList<>();
        ClimaRuta respuesta = con(3, false);
        boolean activo = true;
        boolean caido = false;

        @Override
        public ClimaRuta evaluar(List<Coordenada> camino) {
            caminos.add(camino);
            if (caido) {
                throw new ServicioExternoNoDisponibleException("sin respuesta");
            }
            return respuesta;
        }

        @Override
        public boolean activo() {
            return activo;
        }

        PanoramaClima panorama = PanoramaClima.de(true, List.of());

        @Override
        public PanoramaClima panorama() {
            if (caido) {
                throw new ServicioExternoNoDisponibleException("sin respuesta");
            }
            return panorama;
        }
    }

    /** Un cuadrado alrededor de un punto (± 0.2 grados, unos 22 km). */
    private static List<Coordenada> cuadrado(Coordenada c) {
        return List.of(new Coordenada(c.latitud() - 0.2, c.longitud() - 0.2),
                new Coordenada(c.latitud() - 0.2, c.longitud() + 0.2),
                new Coordenada(c.latitud() + 0.2, c.longitud() + 0.2),
                new Coordenada(c.latitud() + 0.2, c.longitud() - 0.2));
    }

    private static ZonaClima zona(int nivel, Coordenada centro) {
        return new ZonaClima(nivel, "x", "Lluvias", null, null, LocalDate.of(2026, 12, 1), false, "SENAMHI",
                List.of(cuadrado(centro)));
    }

    private static ClimaRuta con(int nivel, boolean desactualizado) {
        return new ClimaRuta(ClimaRuta.Estado.CON_AVISOS, List.of(new AvisoClima(nivel,
                nivel == 4 ? "Rojo" : nivel == 3 ? "Naranja" : "Amarillo", "Activación de quebradas", "Lluvias",
                "Estar atentos", 12.8, LocalDate.of(2026, 12, 1), desactualizado, "SENAMHI vía FENIA")), true);
    }

    private final EnviosEnMemoria envios = new EnviosEnMemoria();
    private final PedidosEnMemoria pedidos = new PedidosEnMemoria();
    private final DestinosEnMemoria destinos = new DestinosEnMemoria();
    private final SeguimientoEnMemoria seguimiento = new SeguimientoEnMemoria();
    private final Falsos.RutasEnMemoria rutas = new Falsos.RutasEnMemoria();
    private final BandejaEnMemoria bandeja = new BandejaEnMemoria();
    private final ClimaFalso clima = new ClimaFalso();
    private ClimaEnvioService servicio;

    @BeforeEach
    void preparar() {
        EquipoEnMemoria equipo = new EquipoEnMemoria();
        equipo.miembros.add(new MiembroEquipo(1L, "dueno.demo", Rol.DUENO, "dueno@empresa.pe", true, true));
        new AdministrarDestinosService(destinos, destinos, destinos, c -> List.of()).registrarDestino("Mercado Tacna", "Tacna", false);
        destinos.guardarCoordenada(1L, TACNA);
        Lote lote = Lote.nuevo("Palta", new BigDecimal("1000"), LocalDate.of(2026, 11, 30), "Sur", "dueno.demo",
                AHORA.minus(Duration.ofDays(1)), LocalDate.of(2026, 12, 1)).conId(1L);
        pedidos.guardarNuevo(Pedido.nuevo(1L, lote, 1L, Dinero.de("5"), "x1x", AHORA.minus(Duration.ofDays(1))));
        envio(EstadoEnvio.EN_RUTA, AHORA.minus(Duration.ofHours(3)));
        servicio = new ClimaEnvioService(envios, pedidos, destinos, destinos, rutas, seguimiento, clima,
                new AvisosService(new PoliticaAvisos(new BigDecimal("10")), equipo, bandeja, RELOJ),
                bandeja, 2, RELOJ);
    }

    private void envio(EstadoEnvio estado, Instant fecha) {
        envios.envios.clear();
        envios.guardarNuevo(new Envio(null, 1L, 1L, 1L, 1L, estado, fecha,
                estado == EstadoEnvio.PROGRAMADO ? null : fecha, null, "operador.demo"));
    }

    private void conRuta(boolean porCarretera) {
        rutas.guardar(1L, new Trayecto(List.of(SALIDA, MITAD, TACNA), 110_000, 7200, porCarretera, AHORA));
    }

    @Test
    void en_ruta_solo_revisa_el_camino_que_falta_desde_la_ultima_posicion() {
        conRuta(true);
        Coordenada actual = new Coordenada(-17.6, -70.2536);
        seguimiento.guardarPosicion(new Posicion(null, 1L, actual, 5.0, AHORA, AHORA));

        ClimaEnvio resultado = servicio.consultar(1L);

        assertThat(resultado.alcance()).isEqualTo(Alcance.RUTA);
        assertThat(clima.caminos.get(0)).containsExactly(actual, TACNA);
        assertThat(resultado.mensaje()).contains("cruza 1 zona");
    }

    @Test
    void sin_posicion_revisa_toda_la_ruta_y_avisa_si_es_una_linea_recta() {
        conRuta(false);

        assertThat(servicio.consultar(1L).alcance()).isEqualTo(Alcance.LINEA_RECTA);
        assertThat(clima.caminos.get(0)).containsExactly(SALIDA, MITAD, TACNA);
    }

    @Test
    void al_llegar_al_destino_el_camino_sigue_teniendo_dos_puntos() {
        conRuta(true);
        seguimiento.guardarPosicion(new Posicion(null, 1L, TACNA, 5.0, AHORA, AHORA));

        servicio.consultar(1L);

        assertThat(clima.caminos.get(0)).containsExactly(TACNA, TACNA);
    }

    @Test
    void programado_revisa_el_destino_y_sin_ubicacion_lo_dice() {
        envio(EstadoEnvio.PROGRAMADO, AHORA);

        assertThat(servicio.consultar(1L).alcance()).isEqualTo(Alcance.DESTINO);
        assertThat(clima.caminos.get(0)).containsExactly(TACNA, TACNA);

        destinos.coordenadas.clear();
        assertThat(servicio.consultar(1L).alcance()).isEqualTo(Alcance.SIN_UBICACION);
    }

    @Test
    void si_el_servicio_no_responde_no_afirma_que_el_camino_este_libre() {
        conRuta(true);
        clima.caido = true;

        ClimaEnvio resultado = servicio.consultar(1L);

        assertThat(resultado.clima().estado()).isEqualTo(ClimaRuta.Estado.SIN_DATOS);
        assertThat(resultado.mensaje()).contains("no se puede asegurar");
    }

    @Test
    void un_envio_terminado_o_inexistente_no_se_revisa() {
        envio(EstadoEnvio.ENTREGADO, AHORA);
        assertThatThrownBy(() -> servicio.consultar(1L)).isInstanceOf(ConflictoDominioException.class);
        assertThatThrownBy(() -> servicio.consultar(99L)).isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void avisa_por_correo_una_vez_y_otra_solo_si_empeora() {
        conRuta(true);

        servicio.revisar();
        servicio.revisar();
        assertThat(bandeja.todas).hasSize(1);
        Notificacion correo = bandeja.todas.get(0);
        assertThat(correo.tipo()).isEqualTo(TipoAviso.CLIMA_EN_RUTA);
        assertThat(correo.asunto()).isEqualTo("Aviso de clima naranja (envío 1)");
        assertThat(correo.cuerpo()).contains("Mercado Tacna").contains("13 km")
                .contains("Fuente: SENAMHI vía FENIA.").contains("Datos: FENIA · Balexus (https://balexus.com/fenia).")
                .doesNotContain("oficial");

        clima.respuesta = con(4, false);
        servicio.revisar();
        assertThat(bandeja.todas).hasSize(2);
    }

    @Test
    void no_pasa_del_tope_diario_de_correos() {
        conRuta(true);
        for (int i = 0; i < 2; i++) {
            envios.guardarNuevo(new Envio(null, 1L, 1L, 1L, 1L, EstadoEnvio.EN_RUTA, AHORA, AHORA, null, "x1x"));
        }

        servicio.revisar();

        assertThat(clima.caminos).hasSize(3);
        assertThat(bandeja.todas).hasSize(2);
    }

    @Test
    void no_manda_correo_por_amarillo_ni_por_un_pronostico_atrasado() {
        conRuta(true);
        clima.respuesta = con(2, false);
        servicio.revisar();
        clima.respuesta = con(4, true);
        servicio.revisar();

        assertThat(bandeja.todas).isEmpty();
    }

    @Test
    void no_revisa_envios_abandonados_ni_con_el_servicio_apagado_o_caido() {
        envio(EstadoEnvio.EN_RUTA, AHORA.minus(Duration.ofDays(8)));
        servicio.revisar();
        assertThat(clima.caminos).isEmpty();

        envio(EstadoEnvio.EN_RUTA, AHORA);
        clima.activo = false;
        servicio.revisar();
        assertThat(clima.caminos).isEmpty();
        assertThat(servicio.consultar(1L).clima().estado()).isEqualTo(ClimaRuta.Estado.DESACTIVADO);

        clima.activo = true;
        clima.caido = true;
        servicio.revisar();
        assertThat(bandeja.todas).isEmpty();
    }

    @Test
    void el_mapa_trae_las_zonas_y_cada_envio_con_su_camino_y_el_peor_aviso_que_toca() {
        conRuta(true);
        Coordenada actual = new Coordenada(-17.6, -70.2536);
        seguimiento.guardarPosicion(new Posicion(null, 1L, actual, 5.0, AHORA, AHORA));
        // Un aviso rojo detrás del vehículo (ya pasó) y uno naranja en el destino.
        clima.panorama = PanoramaClima.de(true, List.of(zona(4, SALIDA), zona(3, TACNA)));

        MapaClima mapa = servicio.mapa();

        assertThat(mapa.clima().zonas()).hasSize(2);
        assertThat(mapa.envios()).singleElement().satisfies(e -> {
            assertThat(e.nombreDestino()).isEqualTo("Mercado Tacna");
            assertThat(e.destino()).isEqualTo(TACNA);
            assertThat(e.posicion()).isEqualTo(actual);
            assertThat(e.camino()).doesNotContain(SALIDA).contains(TACNA);
            assertThat(e.nivelClima()).isEqualTo(3);
        });
    }

    @Test
    void sin_servicio_de_clima_el_mapa_igual_muestra_los_envios() {
        envio(EstadoEnvio.PROGRAMADO, AHORA);
        clima.caido = true;
        assertThat(servicio.mapa().clima().estado()).isEqualTo(ClimaRuta.Estado.SIN_DATOS);
        assertThat(servicio.mapa().envios()).singleElement().satisfies(e -> {
            assertThat(e.camino()).isEmpty();
            assertThat(e.posicion()).isNull();
            assertThat(e.nivelClima()).isZero();
        });
        clima.activo = false;
        assertThat(servicio.mapa().clima().estado()).isEqualTo(ClimaRuta.Estado.DESACTIVADO);
    }

    @Test
    void una_zona_sabe_si_un_punto_cae_dentro() {
        ZonaClima z = zona(2, TACNA);
        assertThat(z.contiene(TACNA)).isTrue();
        assertThat(z.contiene(SALIDA)).isFalse();
        assertThat(PanoramaClima.de(true, List.of(z, zona(4, SALIDA))).nivelEn(List.of(TACNA))).isEqualTo(2);
        assertThat(PanoramaClima.de(true, List.of()).estado()).isEqualTo(ClimaRuta.Estado.SIN_AVISOS);
    }
}
