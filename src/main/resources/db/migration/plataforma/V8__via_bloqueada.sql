-- Vías bloqueadas que reportan los conductores y los negocios. Va en la base de la plataforma porque una vía
-- cortada afecta a todos: cada negocio ve los reportes de todos (sin saber quién reportó), y solo retira los suyos.
CREATE TABLE via_bloqueada (
    id_via                BIGINT        NOT NULL AUTO_INCREMENT,
    identificador_negocio VARCHAR(31)   NOT NULL,
    latitud               DECIMAL(9, 6) NOT NULL,
    longitud              DECIMAL(9, 6) NOT NULL,
    tipo_via              VARCHAR(20)   NOT NULL,
    descripcion           VARCHAR(200)  NULL,
    origen                VARCHAR(12)   NOT NULL,
    id_envio              BIGINT        NULL,
    reportado_por         VARCHAR(80)   NOT NULL,
    fecha_reporte         TIMESTAMP     NOT NULL,
    fecha_vence           TIMESTAMP     NOT NULL,
    fecha_retiro          TIMESTAMP     NULL,
    PRIMARY KEY (id_via),
    KEY ix_via_vence (fecha_vence),
    KEY ix_via_negocio (identificador_negocio, fecha_reporte)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
