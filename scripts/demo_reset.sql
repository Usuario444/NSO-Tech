BEGIN;
DO $$
BEGIN
    IF current_database() <> 'ecommerce_db'
        OR inet_server_addr() IS DISTINCT FROM '127.0.0.1'::inet
        OR current_setting('ecommerce.demo_reset', true) IS DISTINCT FROM 'CONFIRMAR'
    THEN
        RAISE EXCEPTION 'La limpieza requiere la base local ecommerce_db y confirmación explícita';
    END IF;
END $$;

TRUNCATE ecommerce.detalle_pedido, ecommerce.pedidos, ecommerce.productos, ecommerce.clientes RESTART IDENTITY;
COMMIT;
