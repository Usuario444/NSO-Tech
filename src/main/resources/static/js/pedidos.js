import {
  acceso, detallePedido, enviar, estado, moneda, mostrarError, nodo, porId, seleccionarCliente
} from './api.js';

const formulario = porId('pedido-form');
const buscadorCliente = porId('buscar-cliente');
const selectorCliente = porId('cliente');
const coincidencias = porId('coincidencias-clientes');
const lineas = porId('lineas');
const lista = porId('pedidos');
let clientes = [];
let catalogo = [];

function normalizarBusqueda(texto) {
  return texto.normalize('NFD').replace(/\p{M}/gu, '').toLocaleLowerCase('es-PE').trim();
}

function filtrarClientes() {
  const consulta = normalizarBusqueda(buscadorCliente.value);
  const encontrados = consulta ? clientes.filter(({ nombre, email }) =>
    normalizarBusqueda(nombre).includes(consulta) || normalizarBusqueda(email).includes(consulta)) : clientes;
  seleccionarCliente(selectorCliente, encontrados, selectorCliente.value);
  coincidencias.textContent = !consulta ? ''
    : encontrados.length === 0 ? 'No se encontraron clientes.'
      : encontrados.length === 1 ? '1 cliente encontrado.' : encontrados.length + ' clientes encontrados.';
}

function seleccionarProducto(select, id) {
  select.replaceChildren(nodo('option', { value: '' }, 'Elige un producto'),
    ...catalogo.map(({ idProducto, nombre }) => nodo('option', { value: idProducto }, nombre)));
  select.value = id;
}

function estimar() {
  const precios = new Map(catalogo.map((producto) => [String(producto.idProducto), producto.precio]));
  let total = 0;
  for (const linea of lineas.children) {
    const precio = Math.round(Number(precios.get(linea.querySelector('select').value) || 0) * 100);
    const cantidad = Number(linea.querySelector('input').value) || 0;
    const subtotal = precio * cantidad;
    linea.querySelector('output').value = moneda(subtotal / 100);
    total += subtotal;
  }
  porId('estimado').value = moneda(total / 100);
}

function agregarLinea(enfocar = false) {
  const select = nodo('select', { required: '', 'aria-label': 'Producto' });
  seleccionarProducto(select, '');
  const cantidad = nodo('input', { type: 'number', min: '1', max: '2147483647', step: '1', value: '1', required: '',
    'aria-label': 'Cantidad' });
  const quitar = nodo('button', { type: 'button', 'aria-label': 'Quitar este producto' }, 'Quitar');
  const fila = nodo('div', { class: 'linea' },
    nodo('label', {}, 'Producto', select),
    nodo('label', {}, 'Cantidad', cantidad),
    nodo('div', { class: 'linea-acciones' }, nodo('output'), quitar));
  quitar.addEventListener('click', () => {
    fila.remove();
    if (lineas.children.length === 0) agregarLinea();
    porId('agregar-linea').disabled = false;
    porId('agregar-linea').focus();
    estimar();
  });
  lineas.append(fila);
  porId('agregar-linea').disabled = lineas.children.length >= 50;
  if (enfocar) select.focus();
  estimar();
}

async function cargarPedidos() {
  const pedidos = await acceso('/api/pedidos');
  lista.replaceChildren(...pedidos.map((pedido) => detallePedido(pedido)));
  porId('pedidos-vacio').hidden = pedidos.length > 0;
}

porId('agregar-linea').addEventListener('click', () => agregarLinea(true));
lineas.addEventListener('input', estimar);
buscadorCliente.addEventListener('input', filtrarClientes);
buscadorCliente.addEventListener('keydown', (evento) => {
  if (evento.key === 'Enter' && !evento.isComposing) {
    evento.preventDefault();
    selectorCliente.focus();
  }
});

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  enviar(formulario, async () => {
    const idCliente = Number(selectorCliente.value);
    const detalles = Array.from(lineas.children, (linea) => ({
      idProducto: Number(linea.querySelector('select').value),
      cantidad: Number(linea.querySelector('input').value)
    }));
    const pedido = await acceso('/api/pedidos', { metodo: 'POST', datos: { idCliente, detalles } });
    lineas.replaceChildren();
    agregarLinea();
    await cargarPedidos();
    estado('Pedido guardado por ' + moneda(pedido.total) + '.', 'exito');
  });
});

try {
  const [clientesRegistrados, productos] = await Promise.all([
    acceso('/api/clientes'),
    acceso('/api/productos')
  ]);
  catalogo = productos;
  clientes = clientesRegistrados;
  filtrarClientes();
  buscadorCliente.disabled = clientes.length === 0;
  await cargarPedidos();
  agregarLinea();

  const falta = [];
  if (!clientes.length) falta.push('Registra un cliente');
  if (!productos.length) falta.push('agrega un producto');
  if (falta.length) {
    porId('pedido-ayuda').textContent = falta.join(' y ') + ' para poder crear un pedido.';
    porId('pedido-ayuda').hidden = false;
    formulario.querySelector('button[type="submit"]').disabled = true;
    porId('agregar-linea').disabled = !productos.length;
  }
  estado();
} catch (error) {
  mostrarError(error);
  formulario.querySelector('button[type="submit"]').disabled = true;
}
