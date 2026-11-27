import { acceso, estado, fecha, moneda, mostrarError, nodo, porId, rutaCliente } from './api.js';

try {
  const [clientes, productos, pedidos] = await Promise.all(
    ['/api/clientes', '/api/productos', '/api/pedidos'].map((ruta) => acceso(ruta)));
  const nombres = new Map(clientes.map((cliente) => [cliente.idCliente, cliente.nombre]));
  porId('total-clientes').textContent = clientes.length;
  porId('total-productos').textContent = productos.length;
  porId('total-pedidos').textContent = pedidos.length;
  const centimos = pedidos.reduce((total, pedido) => total + Math.round(Number(pedido.total) * 100), 0);
  porId('total-ventas').textContent = moneda(centimos / 100);
  porId('actividad').replaceChildren(...pedidos.slice(0, 8).map((pedido) => nodo('tr', {},
    nodo('td', {}, '#' + pedido.idPedido),
    nodo('td', {}, nodo('a', { href: rutaCliente(pedido.idCliente) }, nombres.get(pedido.idCliente) ?? '#' + pedido.idCliente)),
    nodo('td', {}, fecha(pedido.fechaPedido)), nodo('td', { class: 'numero' }, moneda(pedido.total)))));
  porId('actividad-vacia').hidden = pedidos.length > 0;
  estado();
} catch (error) {
  mostrarError(error);
}
