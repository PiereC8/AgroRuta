-- Mismo arreglo que V30, para otros datos que se escriben a mano.
-- 1) Chacra de origen: una sola forma por chacra ("chacra sur" y "Chacra  Sur" quedan "Chacra Sur", la del lote
--    más antiguo), sin espacios de más y con la primera letra en mayúscula.
-- 2) Placa: en mayúsculas y con guion ("abc123" queda "ABC-123").
-- 3) Destino: un solo espacio entre palabras en el nombre y la ciudad.
-- Si al arreglar una placa o un nombre de destino quedara igual a otro ya registrado, esa fila se deja como está
-- (no se borra nada); el Dueño puede desactivar la repetida.

CREATE TEMPORARY TABLE chacra_unificada (
    nombre VARCHAR(120) COLLATE utf8mb4_0900_ai_ci NOT NULL,
    PRIMARY KEY (nombre)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT IGNORE INTO chacra_unificada (nombre)
SELECT CONCAT(UPPER(LEFT(limpio, 1)), SUBSTRING(limpio, 2))
FROM (SELECT TRIM(REGEXP_REPLACE(chacra_origen, '[[:space:]]+', ' ')) AS limpio, id_lote FROM lote) l
ORDER BY id_lote;

UPDATE lote l
JOIN chacra_unificada u
  ON u.nombre = TRIM(REGEXP_REPLACE(l.chacra_origen, '[[:space:]]+', ' ')) COLLATE utf8mb4_0900_ai_ci
SET l.chacra_origen = u.nombre;

DROP TEMPORARY TABLE chacra_unificada;

CREATE TEMPORARY TABLE placa_nueva AS
SELECT id_vehiculo,
       CONCAT(LEFT(junta, 3), '-', SUBSTRING(junta, 4)) AS placa
FROM (SELECT id_vehiculo, UPPER(REGEXP_REPLACE(placa_vehiculo, '[-[:space:]]', '')) AS junta FROM vehiculo) v;

CREATE TEMPORARY TABLE placa_repetida AS
SELECT placa FROM placa_nueva GROUP BY placa HAVING COUNT(*) > 1;

UPDATE vehiculo v
JOIN placa_nueva n ON n.id_vehiculo = v.id_vehiculo
LEFT JOIN placa_repetida r ON r.placa = n.placa
SET v.placa_vehiculo = n.placa
WHERE r.placa IS NULL;

DROP TEMPORARY TABLE placa_repetida;
DROP TEMPORARY TABLE placa_nueva;

CREATE TEMPORARY TABLE destino_nuevo AS
SELECT id_destino_venta, TRIM(REGEXP_REPLACE(nombre_destino, '[[:space:]]+', ' ')) AS nombre
FROM destino_venta;

CREATE TEMPORARY TABLE destino_repetido AS
SELECT nombre FROM destino_nuevo GROUP BY nombre HAVING COUNT(*) > 1;

UPDATE destino_venta d
JOIN destino_nuevo n ON n.id_destino_venta = d.id_destino_venta
LEFT JOIN destino_repetido r ON r.nombre = n.nombre
SET d.nombre_destino = n.nombre
WHERE r.nombre IS NULL;

UPDATE destino_venta
SET ciudad_destino = TRIM(REGEXP_REPLACE(ciudad_destino, '[[:space:]]+', ' '));

DROP TEMPORARY TABLE destino_repetido;
DROP TEMPORARY TABLE destino_nuevo;
