-- Integración (2): DNI del conductor (para su licencia) y la última revisión del SOAT y de la licencia.
ALTER TABLE transportista
    ADD COLUMN dni_transportista CHAR(8) NULL;

CREATE TABLE vigencia_transporte (
    tipo_vigencia VARCHAR(10)  NOT NULL,
    id_registro   BIGINT       NOT NULL,
    detalle       VARCHAR(200) NULL,
    fecha_vence   DATE         NULL,
    estado        VARCHAR(40)  NULL,
    simulado      BOOLEAN      NOT NULL DEFAULT FALSE,
    revisado_en   TIMESTAMP    NOT NULL,
    PRIMARY KEY (tipo_vigencia, id_registro)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
