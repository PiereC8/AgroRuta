-- Vistas de solo lectura para el servicio de consultas (panel y reportes). Ese servicio entra con un usuario que solo
-- puede leer estas vistas: SQL SECURITY DEFINER hace que no necesite permiso sobre las tablas.
-- No llevan claves, correos, documentos ni teléfonos.

CREATE SQL SECURITY DEFINER VIEW vista_entrega AS
SELECT l.id_liquidacion,
       l.id_pedido,
       l.fecha_entrega,
       p.id_destino_venta,
       c.nombre_comprador,
       lo.producto_lote,
       d.nombre_destino,
       l.cantidad_despachada_kg,
       l.cantidad_recibida_kg,
       l.merma_kg,
       l.rechazo_kg,
       l.ingreso_real,
       l.costo_flete_total,
       l.ganancia_real,
       l.ganancia_esperada,
       l.perdida_merma_rechazo,
       EXISTS (SELECT 1 FROM pago pg WHERE pg.id_liquidacion = l.id_liquidacion
               AND pg.estado_pago = 'APROBADO') AS cobrada
FROM liquidacion l
         JOIN pedido p ON p.id_pedido = l.id_pedido
         JOIN lote lo ON lo.id_lote = l.id_lote
         JOIN destino_venta d ON d.id_destino_venta = p.id_destino_venta
         JOIN comprador c ON c.id_comprador = p.id_comprador;

CREATE SQL SECURITY DEFINER VIEW vista_pago_aprobado AS
SELECT pg.id_pago,
       pg.monto,
       pg.fecha_actualizacion AS fecha_pago,
       lo.producto_lote,
       p.id_destino_venta
FROM pago pg
         JOIN liquidacion l ON l.id_liquidacion = pg.id_liquidacion
         JOIN pedido p ON p.id_pedido = l.id_pedido
         JOIN lote lo ON lo.id_lote = l.id_lote
WHERE pg.estado_pago = 'APROBADO';

CREATE SQL SECURITY DEFINER VIEW vista_envio_en_curso AS
SELECT e.id_envio,
       e.estado_envio,
       e.fecha_programada,
       d.nombre_destino,
       c.nombre_comprador,
       p.cantidad_kg
FROM envio e
         JOIN pedido p ON p.id_pedido = e.id_pedido
         JOIN destino_venta d ON d.id_destino_venta = p.id_destino_venta
         JOIN comprador c ON c.id_comprador = p.id_comprador
WHERE e.estado_envio IN ('PROGRAMADO', 'EN_RUTA');

CREATE SQL SECURITY DEFINER VIEW vista_destino_activo AS
SELECT id_destino_venta, nombre_destino
FROM destino_venta
WHERE destino_activo = TRUE;
