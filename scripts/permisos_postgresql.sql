\getenv password PG_RUNTIME_PASSWORD

BEGIN;

SELECT format('CREATE ROLE ecommerce_app LOGIN PASSWORD %L', :'password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ecommerce_app')
\gexec

GRANT USAGE ON SCHEMA ecommerce TO ecommerce_app;
REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA ecommerce FROM ecommerce_app;
REVOKE ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA ecommerce FROM ecommerce_app;

GRANT SELECT ON ecommerce.clientes, ecommerce.pedidos, ecommerce.detalle_pedido TO ecommerce_app;
GRANT SELECT, INSERT, UPDATE ON ecommerce.productos TO ecommerce_app;

SELECT format('GRANT USAGE ON SEQUENCE %s TO ecommerce_app',
              pg_get_serial_sequence('ecommerce.productos', 'id_producto'))
\gexec

COMMIT;
