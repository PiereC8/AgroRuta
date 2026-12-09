package pe.agroruta.infrastructure.adapter.out.persistence;

import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.Vehiculo;
import pe.agroruta.domain.port.out.TransporteRepositoryPort;

// RFF-04: guarda y lee transportistas y vehículos en MySQL (JdbcTemplate).
public class TransporteJdbcAdapter implements TransporteRepositoryPort {

    private static final String COLUMNAS_TRANSPORTISTA =
            "id_transportista, nombre_transportista, telefono_transportista, transportista_activo, dni_transportista";
    private static final String COLUMNAS_VEHICULO =
            "id_vehiculo, id_transportista, placa_vehiculo, capacidad_kg, vehiculo_activo";

    private static final RowMapper<Transportista> FILA_TRANSPORTISTA = (rs, fila) -> new Transportista(
            rs.getLong("id_transportista"),
            rs.getString("nombre_transportista"),
            rs.getString("telefono_transportista"),
            rs.getBoolean("transportista_activo"),
            rs.getString("dni_transportista"));

    private static final RowMapper<Vehiculo> FILA_VEHICULO = (rs, fila) -> new Vehiculo(
            rs.getLong("id_vehiculo"),
            rs.getLong("id_transportista"),
            rs.getString("placa_vehiculo"),
            rs.getBigDecimal("capacidad_kg"),
            rs.getBoolean("vehiculo_activo"));

    private final JdbcTemplate jdbc;

    public TransporteJdbcAdapter(DataSource negociosDataSource) {
        this.jdbc = new JdbcTemplate(negociosDataSource);
    }

    @Override
    public Transportista guardarTransportista(Transportista transportista) {
        long id = Sql.insertar(jdbc, "INSERT INTO transportista (nombre_transportista, telefono_transportista, "
                        + "transportista_activo, dni_transportista) VALUES (?, ?, ?, ?)",
                transportista.nombreTransportista(), transportista.telefonoTransportista(),
                transportista.transportistaActivo(), transportista.dniTransportista());
        return transportista.conId(id);
    }

    @Override
    public void actualizarTransportista(Transportista transportista) {
        jdbc.update("UPDATE transportista SET nombre_transportista = ?, telefono_transportista = ?, "
                        + "dni_transportista = ? WHERE id_transportista = ?",
                transportista.nombreTransportista(), transportista.telefonoTransportista(),
                transportista.dniTransportista(), transportista.idTransportista());
    }

    @Override
    public Optional<Transportista> buscarTransportista(Long idTransportista) {
        return jdbc.query("SELECT " + COLUMNAS_TRANSPORTISTA + " FROM transportista WHERE id_transportista = ?",
                FILA_TRANSPORTISTA, idTransportista).stream().findFirst();
    }

    @Override
    public List<Transportista> listarTransportistas() {
        return jdbc.query("SELECT " + COLUMNAS_TRANSPORTISTA + " FROM transportista WHERE transportista_activo = TRUE "
                + "ORDER BY nombre_transportista", FILA_TRANSPORTISTA);
    }

    @Override
    public boolean existeTransportistaPorDni(String dniTransportista, Long idExcluido) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM transportista WHERE dni_transportista = ? "
                        + "AND transportista_activo = TRUE AND id_transportista <> ?", Integer.class,
                dniTransportista, idExcluido == null ? 0L : idExcluido);
        return total != null && total > 0;
    }

    @Override
    public boolean existeVehiculoPorPlaca(String placaVehiculo) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM vehiculo WHERE placa_vehiculo = ?", Integer.class,
                placaVehiculo);
        return total != null && total > 0;
    }

    @Override
    public Vehiculo guardarVehiculo(Vehiculo vehiculo) {
        long id = Sql.insertar(jdbc, "INSERT INTO vehiculo (id_transportista, placa_vehiculo, capacidad_kg, "
                        + "vehiculo_activo) VALUES (?, ?, ?, ?)",
                vehiculo.idTransportista(), vehiculo.placaVehiculo(), vehiculo.capacidadKg(),
                vehiculo.vehiculoActivo());
        return vehiculo.conId(id);
    }

    @Override
    public Optional<Vehiculo> buscarVehiculo(Long idVehiculo) {
        return jdbc.query("SELECT " + COLUMNAS_VEHICULO + " FROM vehiculo WHERE id_vehiculo = ?", FILA_VEHICULO,
                idVehiculo).stream().findFirst();
    }

    @Override
    public List<Vehiculo> listarVehiculos() {
        return jdbc.query("SELECT " + COLUMNAS_VEHICULO + " FROM vehiculo WHERE vehiculo_activo = TRUE "
                + "ORDER BY placa_vehiculo", FILA_VEHICULO);
    }
}
