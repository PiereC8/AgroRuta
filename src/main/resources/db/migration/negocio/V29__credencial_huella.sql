-- Entrar con huella (WebAuthn): la llave pública de cada equipo registrado (Windows Hello, celular).
-- La huella nunca llega al sistema: el equipo firma un desafío y aquí solo se revisa la firma.
-- id_credencial y llave_publica van en base64url; el id es ASCII para que el índice único quepa.
CREATE TABLE credencial_huella (
    id_huella        BIGINT        NOT NULL AUTO_INCREMENT,
    id_usuario       BIGINT        NOT NULL,
    id_credencial    VARCHAR(1400) CHARACTER SET ascii NOT NULL,
    llave_publica    TEXT          NOT NULL,
    contador_firmas  BIGINT        NOT NULL,
    nombre_equipo    VARCHAR(60)   NOT NULL,
    fecha_registro   TIMESTAMP(3)  NOT NULL,
    ultimo_uso       TIMESTAMP(3)  NULL,
    PRIMARY KEY (id_huella),
    UNIQUE KEY uk_credencial_huella (id_credencial),
    KEY ix_credencial_huella_usuario (id_usuario),
    CONSTRAINT fk_credencial_huella_usuario FOREIGN KEY (id_usuario) REFERENCES usuario (id_usuario)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
