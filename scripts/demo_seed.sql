BEGIN;

LOCK TABLE clientes, productos, pedidos, detalle_pedido IN SHARE ROW EXCLUSIVE MODE;

-- Los IDs 1 a 99 se reservan para las semillas. La aplicación genera IDs desde 100.
INSERT INTO clientes (id_cliente, nombre, email, telefono, fecha_registro) VALUES
    (1, 'Lucía Álvarez', 'lucia.alvarez@example.com', '987654321', '2026-10-05'),
    (2, 'Martín Flores', 'martin.flores@example.com', '965432187', '2026-10-12'),
    (3, 'Camila Soto', 'camila.soto@example.com', NULL, '2026-10-16')
ON CONFLICT (id_cliente) DO NOTHING;

INSERT INTO productos (id_producto, nombre, precio) VALUES
    (1, 'Mochila urbana', 129.90),
    (2, 'Botella térmica', 59.90),
    (3, 'Cuaderno de tapa dura', 24.50),
    (4, 'Organizador de escritorio', 45.00)
ON CONFLICT (id_producto) DO NOTHING;

INSERT INTO pedidos (id_pedido, id_cliente, fecha_pedido, total) VALUES
    (1, 1, '2026-10-10', 249.70),
    (2, 1, '2026-10-21', 24.50),
    (3, 2, '2026-10-27', 45.00)
ON CONFLICT (id_pedido) DO NOTHING;

INSERT INTO detalle_pedido (id_detalle, id_pedido, id_producto, cantidad, precio_unitario, subtotal) VALUES
    (1, 1, 1, 1, 129.90, 129.90),
    (2, 1, 2, 2, 59.90, 119.80),
    (3, 2, 3, 1, 24.50, 24.50),
    (4, 3, 4, 1, 45.00, 45.00)
ON CONFLICT (id_detalle) DO NOTHING;

COMMIT;
