package pe.agroruta.domain.model;

import java.util.List;

/** Lo que dice el servicio de clima sobre un camino. */
public record ClimaRuta(Estado estado, List<AvisoClima> avisos, boolean datosCompletos) {

    /** Desde este nivel (naranja) se avisa por correo; los amarillos solo se ven en pantalla. */
    public static final int NIVEL_GRAVE = 3;

    public enum Estado {
        CON_AVISOS,
        SIN_AVISOS,
        /** No se sabe: el servicio o su fuente no respondió. Nunca se interpreta como camino libre. */
        SIN_DATOS,
        /** No hay un servicio de clima conectado. */
        DESACTIVADO
    }

    public ClimaRuta {
        avisos = List.copyOf(avisos);
    }

    public static ClimaRuta sinDatos() {
        return new ClimaRuta(Estado.SIN_DATOS, List.of(), false);
    }

    public static ClimaRuta desactivado() {
        return new ClimaRuta(Estado.DESACTIVADO, List.of(), false);
    }

    /** Avisos que merecen un correo: graves y vigentes. Un pronóstico atrasado no se manda. */
    public List<AvisoClima> graves() {
        return avisos.stream().filter(a -> a.nivel() >= NIVEL_GRAVE && !a.desactualizado()).toList();
    }

    public int nivelMaximo() {
        return avisos.stream().mapToInt(AvisoClima::nivel).max().orElse(0);
    }
}
