-- Cuándo se comprobó el DNI o RUC del comprador en RENIEC o SUNAT. NULL: sin verificar.
ALTER TABLE comprador
    ADD COLUMN documento_verificado_en TIMESTAMP NULL;
