-- Boleta emitida a mano en SUNAT (SEE-SOL o la app Emprender) y registrada en AgroRuta, con el PDF que dio SUNAT.
-- Convive con el comprobante del pago (simulado o beta): no lo reemplaza.
CREATE TABLE boleta_sunat (
    id_boleta_sunat  BIGINT       NOT NULL AUTO_INCREMENT,
    id_pago          BIGINT       NOT NULL,
    serie            CHAR(4)      NOT NULL,
    numero           INT          NOT NULL,
    fecha_emision    DATE         NOT NULL,
    pdf              MEDIUMBLOB   NOT NULL,
    usuario_registro VARCHAR(50)  NOT NULL,
    fecha_registro   TIMESTAMP(3) NOT NULL,
    PRIMARY KEY (id_boleta_sunat),
    UNIQUE KEY uk_boleta_sunat_pago (id_pago),
    UNIQUE KEY uk_boleta_sunat_numero (serie, numero),
    CONSTRAINT fk_boleta_sunat_pago FOREIGN KEY (id_pago) REFERENCES pago (id_pago)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
