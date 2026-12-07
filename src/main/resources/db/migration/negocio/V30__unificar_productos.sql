-- Un mismo producto escrito de distintas formas ("palta", "Palta", "Palta  Hass") queda con un solo nombre.
-- Desde ahora el servidor unifica el nombre al guardar; esto arregla lo que ya estaba guardado.
-- Se comparan sin mayúsculas ni tildes (utf8mb4_0900_ai_ci) y con un solo espacio entre palabras.

CREATE TEMPORARY TABLE producto_unificado (
    nombre VARCHAR(80) COLLATE utf8mb4_0900_ai_ci NOT NULL,
    PRIMARY KEY (nombre)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Nombre elegido: el del lote más antiguo; si el producto solo tiene precios, el del precio más reciente.
-- Se guarda limpio: sin espacios de más y con la primera letra en mayúscula.
INSERT IGNORE INTO producto_unificado (nombre)
SELECT CONCAT(UPPER(LEFT(limpio, 1)), SUBSTRING(limpio, 2))
FROM (SELECT TRIM(REGEXP_REPLACE(producto_lote, '[[:space:]]+', ' ')) AS limpio, id_lote FROM lote) l
ORDER BY id_lote;

INSERT IGNORE INTO producto_unificado (nombre)
SELECT CONCAT(UPPER(LEFT(limpio, 1)), SUBSTRING(limpio, 2))
FROM (SELECT TRIM(REGEXP_REPLACE(producto_lote, '[[:space:]]+', ' ')) AS limpio, fecha_actualizacion
      FROM precio_destino) p
ORDER BY fecha_actualizacion DESC;

UPDATE lote l
JOIN producto_unificado u
  ON u.nombre = TRIM(REGEXP_REPLACE(l.producto_lote, '[[:space:]]+', ' ')) COLLATE utf8mb4_0900_ai_ci
SET l.producto_lote = u.nombre;

-- Si un destino tiene dos precios del mismo producto escrito distinto, queda el más reciente.
DELETE p
FROM precio_destino p
JOIN precio_destino q
  ON q.id_destino_venta = p.id_destino_venta
 AND q.producto_lote COLLATE utf8mb4_bin <> p.producto_lote COLLATE utf8mb4_bin
 AND TRIM(REGEXP_REPLACE(q.producto_lote, '[[:space:]]+', ' ')) COLLATE utf8mb4_0900_ai_ci
   = TRIM(REGEXP_REPLACE(p.producto_lote, '[[:space:]]+', ' ')) COLLATE utf8mb4_0900_ai_ci
 AND (q.fecha_actualizacion > p.fecha_actualizacion
      OR (q.fecha_actualizacion = p.fecha_actualizacion
          AND q.producto_lote COLLATE utf8mb4_bin < p.producto_lote COLLATE utf8mb4_bin));

UPDATE precio_destino p
JOIN producto_unificado u
  ON u.nombre = TRIM(REGEXP_REPLACE(p.producto_lote, '[[:space:]]+', ' ')) COLLATE utf8mb4_0900_ai_ci
SET p.producto_lote = u.nombre,
    p.fecha_actualizacion = p.fecha_actualizacion;

DROP TEMPORARY TABLE producto_unificado;
