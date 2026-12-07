-- Telegram: el bot le manda sus viajes al conductor. Va en la base de la plataforma porque el mensaje de Telegram
-- llega sin decir de qué negocio es: el código de conexión y el chat dicen a qué negocio y conductor pertenece.

-- Código de un solo uso del enlace «Conectar Telegram» (se guarda su hash, como los enlaces de seguimiento).
CREATE TABLE codigo_telegram (
    hash_codigo           CHAR(64)    NOT NULL,
    identificador_negocio VARCHAR(31) NOT NULL,
    id_transportista      BIGINT      NOT NULL,
    fecha_expiracion      TIMESTAMP   NOT NULL,
    codigo_usado          BOOLEAN     NOT NULL DEFAULT FALSE,
    fecha_creacion        TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (hash_codigo),
    KEY ix_codigo_conductor (identificador_negocio, id_transportista)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Qué chat de Telegram tiene cada conductor de cada negocio.
CREATE TABLE conexion_telegram (
    identificador_negocio VARCHAR(31) NOT NULL,
    id_transportista      BIGINT      NOT NULL,
    chat_id               BIGINT      NOT NULL,
    fecha_conexion        TIMESTAMP   NOT NULL,
    PRIMARY KEY (identificador_negocio, id_transportista),
    KEY ix_conexion_chat (chat_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Cada viaje mandado por Telegram y cuándo el conductor pulsó «Recibido».
CREATE TABLE aviso_telegram (
    identificador_negocio VARCHAR(31) NOT NULL,
    id_envio              BIGINT      NOT NULL,
    id_transportista      BIGINT      NOT NULL,
    chat_id               BIGINT      NOT NULL,
    fecha_enviado         TIMESTAMP   NOT NULL,
    fecha_recibido        TIMESTAMP   NULL,
    PRIMARY KEY (identificador_negocio, id_envio)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
