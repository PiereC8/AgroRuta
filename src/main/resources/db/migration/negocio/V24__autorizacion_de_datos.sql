-- Cuándo autorizó el comprador que se consulten sus datos en RENIEC o SUNAT (Ley 29733). NULL: no autorizó.
ALTER TABLE comprador
    ADD COLUMN autorizacion_datos_en TIMESTAMP NULL;
