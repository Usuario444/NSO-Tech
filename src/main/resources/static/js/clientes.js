import { acceso, estado, fecha, mostrarError, nodo, porId, rutaCliente } from './api.js';

const filtro = porId('buscar');
let clientes = [];

function mostrarClientes() {
  const inicio = filtro.value.trim().toLocaleLowerCase('es-PE');
  const filtrados = clientes.filter((cliente) =>
    [cliente.nombre, cliente.email].some((texto) => texto.toLocaleLowerCase('es-PE').includes(inicio)));
  porId('clientes').replaceChildren(...filtrados.map((cliente) => {
    const editar = nodo('a', { class: 'boton', href: '/cliente-editar.html?id=' + cliente.idCliente },
      'Actualizar');
    const eliminar = nodo('a', { class: 'boton accion-peligro', href: '/cliente-eliminar.html?id=' + cliente.idCliente },
      'Eliminar');
    return nodo('tr', {},
      nodo('td', {}, nodo('strong', {}, cliente.nombre), nodo('span', { class: 'secundario' },
        '#' + cliente.idCliente + ' · ' + fecha(cliente.fechaRegistro))),
      nodo('td', {}, cliente.email, nodo('span', { class: 'secundario' }, cliente.telefono || '')),
      nodo('td', {}, nodo('div', { class: 'acciones-tabla' }, editar, eliminar,
        nodo('a', { href: rutaCliente(cliente.idCliente), 'aria-label': 'Ver perfil de ' + cliente.nombre },
          'Perfil'))));
  }));
  porId('clientes-vacio').hidden = filtrados.length > 0;
}

async function cargar() {
  clientes = await acceso('/api/clientes');
  mostrarClientes();
}

filtro.addEventListener('input', mostrarClientes);

try {
  await cargar();
  estado(new URLSearchParams(location.search).has('eliminado') ? 'Cliente eliminado.' : '');
} catch (error) {
  mostrarError(error);
}
