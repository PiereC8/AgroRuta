-- Envío directo a SUNAT: el emisor guarda el XML que firmó, la constancia (CDR) que devolvió SUNAT y el valor resumen
-- (hash de la firma) que va impreso en el PDF. Con el simulador o el proveedor quedan en NULL.
ALTER TABLE comprobante
    ADD COLUMN valor_resumen VARCHAR(64) NULL,
    ADD COLUMN xml_firmado   MEDIUMTEXT  NULL,
    ADD COLUMN cdr_xml       MEDIUMTEXT  NULL;
