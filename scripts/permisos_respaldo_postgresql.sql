\getenv password NSO_PG_BACKUP_PASSWORD

BEGIN;

SELECT format('CREATE ROLE ecommerce_backup LOGIN PASSWORD %L', :'password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ecommerce_backup')
\gexec

GRANT USAGE ON SCHEMA ecommerce TO ecommerce_backup;
GRANT SELECT ON ecommerce.clientes, ecommerce.productos, ecommerce.pedidos, ecommerce.detalle_pedido
    TO ecommerce_backup;

SELECT format('GRANT SELECT ON SEQUENCE %s TO ecommerce_backup', pg_get_serial_sequence(tabla, columna))
FROM (VALUES ('ecommerce.clientes', 'id_cliente'), ('ecommerce.productos', 'id_producto'),
             ('ecommerce.pedidos', 'id_pedido'), ('ecommerce.detalle_pedido', 'id_detalle')) AS ids(tabla, columna)
\gexec

COMMIT;
