package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.RespuestaIa;
import pe.agroruta.domain.port.in.InterpretarLoteUseCase;
import pe.agroruta.domain.port.in.TranscribirVozUseCase;
import pe.agroruta.domain.port.out.AsistenteIaPort;

class TranscribirVozServiceTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-07T15:00:00Z"), ZoneId.of("America/Lima"));
    private static final byte[] AUDIO = {1, 2, 3};

    private final AtomicInteger llamadas = new AtomicInteger();

    private AsistenteIaPort ia(String texto) {
        return new AsistenteIaPort() {
            @Override
            public RespuestaIa responder(String instrucciones, String datos, String pregunta) {
                return new RespuestaIa("", false);
            }

            @Override
            public String transcribir(byte[] audio, String tipo) {
                llamadas.incrementAndGet();
                return texto;
            }
        };
    }

    @Test
    void devuelve_el_texto_limpio_y_recortado_al_largo_del_registro() {
        assertThat(new TranscribirVozService(ia("  300 kilos   de papa \n ayer "), RELOJ, 5)
                .transcribir("demo/ana", AUDIO, "audio/webm")).isEqualTo("300 kilos de papa ayer");
        assertThat(new TranscribirVozService(ia("a".repeat(400)), RELOJ, 5).transcribir("demo/ana", AUDIO, "audio/webm"))
                .hasSize(InterpretarLoteUseCase.MAXIMO_TEXTO);
    }

    @Test
    void sin_audio_muy_largo_o_sin_texto_avisa_y_no_gasta_de_mas() {
        TranscribirVozService servicio = new TranscribirVozService(ia(" "), RELOJ, 5);
        assertThatThrownBy(() -> servicio.transcribir("demo/ana", new byte[0], "audio/webm"))
                .isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.transcribir("demo/ana", null, "audio/webm"))
                .isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.transcribir("demo/ana", new byte[TranscribirVozUseCase.MAXIMO_BYTES + 1],
                "audio/webm")).isInstanceOf(DominioException.class).hasMessageContaining("larga");
        assertThat(llamadas.get()).isZero();
        assertThatThrownBy(() -> servicio.transcribir("demo/ana", AUDIO, "audio/webm"))
                .isInstanceOf(DominioException.class).hasMessageContaining("No se entendió");
        assertThatThrownBy(() -> new TranscribirVozService(ia(null), RELOJ, 5).transcribir("demo/ana", AUDIO, "x"))
                .isInstanceOf(DominioException.class);
    }

    @Test
    void tiene_tope_diario_por_persona() {
        TranscribirVozService servicio = new TranscribirVozService(ia("papa"), RELOJ, 1);
        assertThat(servicio.transcribir("demo/ana", AUDIO, "audio/webm")).isEqualTo("papa");
        assertThatThrownBy(() -> servicio.transcribir("demo/ana", AUDIO, "audio/webm"))
                .isInstanceOf(DominioException.class).hasMessageContaining("límite");
        assertThat(servicio.transcribir("demo/luis", AUDIO, "audio/webm")).isEqualTo("papa");
        assertThat(llamadas.get()).isEqualTo(2);
    }

    @Test
    void sin_ia_el_dictado_no_esta_activado() {
        AsistenteIaPort sinVoz = (instrucciones, datos, pregunta) -> new RespuestaIa("", false);
        assertThatThrownBy(() -> new TranscribirVozService(sinVoz, RELOJ, 5).transcribir("demo/ana", AUDIO, "audio/ogg"))
                .isInstanceOf(DominioException.class).hasMessageContaining("no está activado");
    }
}
