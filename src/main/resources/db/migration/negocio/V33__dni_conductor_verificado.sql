-- DNI del conductor en RENIEC: cuándo se comprobó (NULL: sin verificar) y cuándo autorizó la consulta (Ley 29733).
ALTER TABLE transportista
    ADD COLUMN dni_verificado_en TIMESTAMP NULL,
    ADD COLUMN autorizacion_datos_en TIMESTAMP NULL;

-- Ley 29733: como con los compradores, cada vez que el conductor autoriza o retira el permiso queda una constancia con
-- el texto exacto que se le leyó. Solo se agregan filas.
CREATE TABLE constancia_conductor (
    id_constancia    BIGINT       NOT NULL AUTO_INCREMENT,
    id_transportista BIGINT       NOT NULL,
    documento        CHAR(8)      NULL,
    accion           VARCHAR(10)  NOT NULL,
    version_texto    VARCHAR(10)  NOT NULL,
    texto            VARCHAR(600) NOT NULL,
    medio            VARCHAR(12)  NOT NULL,
    registrada_por   VARCHAR(50)  NOT NULL,
    registrada_en    TIMESTAMP    NOT NULL,
    PRIMARY KEY (id_constancia),
    KEY idx_constancia_conductor (id_transportista, registrada_en),
    CONSTRAINT fk_constancia_conductor FOREIGN KEY (id_transportista) REFERENCES transportista (id_transportista)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
