import { acceso, enviar, estado, moneda, mostrarError, nodo, porId } from './api.js';

const formulario = porId('producto-form');
const cuerpo = porId('productos');
let editando;
let catalogo = [];

function seleccionar(producto) {
  editando = producto?.idProducto;
  formulario.reset();
  porId('producto-titulo').textContent = producto ? 'Actualizar producto' : 'Agregar producto';
  formulario.querySelector('button[type="submit"]').textContent = producto ? 'Guardar cambios' : 'Guardar producto';
  porId('cancelar-producto').hidden = !producto;
  if (producto) {
    formulario.elements.nombre.value = producto.nombre;
    formulario.elements.precio.value = producto.precio;
    formulario.elements.nombre.focus();
  }
}

async function cargar() {
  catalogo = await acceso('/api/productos');
  cuerpo.replaceChildren(...catalogo.map((producto) => {
    const editar = nodo('button', { type: 'button', 'aria-label': 'Actualizar ' + producto.nombre }, 'Editar');
    editar.addEventListener('click', () => seleccionar(producto));
    return nodo('tr', {},
      nodo('td', {}, producto.nombre),
      nodo('td', { class: 'numero' }, moneda(producto.precio)),
      nodo('td', { class: 'acciones-tabla' }, editar));
  }));
  porId('productos-vacio').hidden = catalogo.length > 0;
}

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  enviar(formulario, async () => {
    const datos = Object.fromEntries(new FormData(formulario));
    datos.nombre = datos.nombre.trim();
    const actualizado = Boolean(editando);
    await acceso(actualizado ? '/api/productos/' + editando : '/api/productos',
      { metodo: actualizado ? 'PUT' : 'POST', datos });
    seleccionar();
    await cargar();
    estado(actualizado ? 'Producto actualizado.' : 'Producto agregado.', 'exito');
  });
});

porId('cancelar-producto').addEventListener('click', () => seleccionar());

try {
  await cargar();
  estado();
} catch (error) {
  mostrarError(error);
}
