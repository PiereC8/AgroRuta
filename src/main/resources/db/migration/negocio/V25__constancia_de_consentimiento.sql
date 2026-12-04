-- Ley 29733: cada vez que un comprador autoriza o retira el permiso de consultar sus datos queda una constancia con el
-- texto exacto que se le leyó, su versión, quién la registró, cuándo y por qué medio. Solo se agregan filas.
CREATE TABLE constancia_consentimiento (
    id_constancia  BIGINT       NOT NULL AUTO_INCREMENT,
    id_comprador   BIGINT       NOT NULL,
    documento      VARCHAR(11)  NULL,
    accion         VARCHAR(10)  NOT NULL,
    version_texto  VARCHAR(10)  NOT NULL,
    texto          VARCHAR(600) NOT NULL,
    medio          VARCHAR(12)  NOT NULL,
    registrada_por VARCHAR(50)  NOT NULL,
    registrada_en  TIMESTAMP    NOT NULL,
    PRIMARY KEY (id_constancia),
    KEY idx_constancia_comprador (id_comprador, registrada_en),
    CONSTRAINT fk_constancia_comprador FOREIGN KEY (id_comprador) REFERENCES comprador (id_comprador)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
