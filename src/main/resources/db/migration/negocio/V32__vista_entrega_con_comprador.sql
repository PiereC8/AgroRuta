-- El ranking por comprador del servicio de consultas agrupa por comprador (id), no por nombre: dos compradores
-- que se llaman igual no se suman juntos. La vista suma id_comprador (no es un dato personal).
-- CREATE OR REPLACE conserva el permiso SELECT del usuario agroruta_consultas sobre la vista.

CREATE OR REPLACE SQL SECURITY DEFINER VIEW vista_entrega AS
SELECT l.id_liquidacion,
       l.id_pedido,
       l.fecha_entrega,
       p.id_destino_venta,
       p.id_comprador,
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
