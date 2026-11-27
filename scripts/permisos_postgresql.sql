\getenv password PG_RUNTIME_PASSWORD

BEGIN;

SELECT format('CREATE ROLE ecommerce_app LOGIN PASSWORD %L', :'password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ecommerce_app')
\gexec

GRANT USAGE ON SCHEMA ecommerce TO ecommerce_app;
GRANT SELECT, INSERT ON ALL TABLES IN SCHEMA ecommerce TO ecommerce_app;
GRANT DELETE ON ecommerce.clientes, ecommerce.pedidos, ecommerce.detalle_pedido TO ecommerce_app;
GRANT UPDATE ON ecommerce.clientes, ecommerce.productos TO ecommerce_app;
REVOKE UPDATE ON ecommerce.pedidos, ecommerce.detalle_pedido FROM ecommerce_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA ecommerce TO ecommerce_app;

COMMIT;
