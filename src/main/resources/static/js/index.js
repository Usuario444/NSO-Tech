import { acceso, estado, fecha, moneda, mostrarError, nodo, porId, rutaCliente } from './api.js';

try {
  const [clientes, productos, pedidos, ventas] = await Promise.all(
    ['/api/clientes?limite=1', '/api/productos/conteo', '/api/pedidos/actividad', '/api/pedidos/total'].map((ruta) => acceso(ruta)));
  porId('total-clientes').textContent = clientes.total;
  porId('total-productos').textContent = productos;
  porId('total-pedidos').textContent = pedidos.total;
  porId('total-ventas').textContent = moneda(ventas);
  porId('actividad').replaceChildren(...pedidos.elementos.map((pedido) => nodo('tr', {},
    nodo('td', {}, '#' + pedido.idPedido),
    nodo('td', {}, nodo('a', { href: rutaCliente(pedido.idCliente) }, 'Cliente #' + pedido.idCliente)),
    nodo('td', {}, fecha(pedido.fechaPedido)), nodo('td', { class: 'numero' }, moneda(pedido.total)))));
  porId('actividad-vacia').hidden = pedidos.total > 0;
  estado();
} catch (error) {
  mostrarError(error);
}
