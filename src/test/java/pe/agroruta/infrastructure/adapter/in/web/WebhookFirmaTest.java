package pe.agroruta.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.agroruta.domain.port.in.ConfirmarPagoUseCase;

class WebhookFirmaTest {

    private static final String CLAVE = "clave-secreta-de-prueba";
    private static final String TS = "1704908010";
    private static final String PEDIDO = "bb56a2f1-6aae-46ac-982e-9dcd3581d08e";

    private final ConfirmarPagoUseCase confirmar = mock(ConfirmarPagoUseCase.class);
    private final WebhookPagoController controlador = new WebhookPagoController(confirmar, new FirmaWebhook(CLAVE));

    /** Calculada aparte, siguiendo la plantilla de la documentación. */
    private static String firmar(String texto) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(CLAVE.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "ts=" + TS + ",v1=" + HexFormat.of().formatHex(mac.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
    }

    private static JsonNode cuerpo(String id) throws Exception {
        return new ObjectMapper().readTree("{\"type\":\"payment\",\"data\":{\"id\":\"" + id + "\"}}");
    }

    @Test
    void con_firma_valida_se_procesa() throws Exception {
        when(confirmar.confirmar("1234567890")).thenReturn(true);
        String firma = firmar("id:1234567890;request-id:" + PEDIDO + ";ts:" + TS + ";");

        var respuesta = controlador.pago(cuerpo("1234567890"), firma, PEDIDO, "1234567890");

        assertThat(respuesta.getStatusCode().value()).isEqualTo(200);
        assertThat(respuesta.getBody()).containsEntry("procesado", true);
    }

    @Test
    void sin_firma_con_firma_alterada_o_con_otra_clave_responde_401_y_no_consulta() throws Exception {
        String buena = firmar("id:1234567890;request-id:" + PEDIDO + ";ts:" + TS + ";");
        String alterada = buena.substring(0, buena.length() - 1) + (buena.endsWith("0") ? "1" : "0");

        for (String firma : new String[] {null, "", "ts=" + TS, "v1=abc", alterada, "basura"}) {
            assertThat(controlador.pago(cuerpo("1234567890"), firma, PEDIDO, "1234567890").getStatusCode().value())
                    .as(String.valueOf(firma)).isEqualTo(401);
        }
        assertThat(new WebhookPagoController(confirmar, new FirmaWebhook("otra"))
                .pago(cuerpo("1234567890"), buena, PEDIDO, "1234567890").getStatusCode().value()).isEqualTo(401);
        // Cambiar el request-id también invalida la firma.
        assertThat(controlador.pago(cuerpo("1234567890"), buena, "otro", "1234567890").getStatusCode().value())
                .isEqualTo(401);
        verify(confirmar, never()).confirmar(any());
    }

    @Test
    void el_id_del_cuerpo_debe_ser_el_firmado_de_la_url() throws Exception {
        String firma = firmar("id:1234567890;request-id:" + PEDIDO + ";ts:" + TS + ";");

        assertThat(controlador.pago(cuerpo("9999999999"), firma, PEDIDO, "1234567890").getStatusCode().value())
                .isEqualTo(401);
        assertThat(controlador.pago(cuerpo("1234567890"), firma, PEDIDO, null).getStatusCode().value())
                .as("sin data.id en la URL el id no está firmado").isEqualTo(401);
        verify(confirmar, never()).confirmar(any());
    }

    @Test
    void el_id_va_en_minusculas_y_lo_que_falta_se_quita_de_la_plantilla() throws Exception {
        FirmaWebhook firma = new FirmaWebhook(CLAVE);
        assertThat(firma.valida(firmar("id:ord01jq4s4ky8hwq6na5pxb65b3d3;request-id:" + PEDIDO + ";ts:" + TS + ";"),
                PEDIDO, "ORD01JQ4S4KY8HWQ6NA5PXB65B3D3")).isTrue();
        assertThat(firma.valida(firmar("id:1234567890;ts:" + TS + ";"), null, "1234567890")).isTrue();
        assertThat(firma.valida(firmar("ts:" + TS + ";"), null, null)).isTrue();
    }

    @Test
    void sin_clave_no_se_exige_firma_y_la_clave_no_sale_en_texto() throws Exception {
        when(confirmar.confirmar("1234567890")).thenReturn(true);
        var sinClave = new WebhookPagoController(confirmar, new FirmaWebhook(" "));

        assertThat(sinClave.pago(cuerpo("1234567890"), null, null, null).getStatusCode().value()).isEqualTo(200);
        assertThat(new FirmaWebhook(CLAVE).toString()).doesNotContain(CLAVE);
    }
}
