import { acceso, enviar, estado, moneda, mostrarError, nodo, porId } from './api.js';

const formulario = porId('producto-form');
const panelFormulario = formulario.closest('.panel');
const cuerpo = porId('productos');
let editando;
let catalogo = [];
let guardando = false;
const filas = new Map();

function marcarFilaEditada() {
  for (const fila of cuerpo.children) {
    fila.classList.toggle('en-edicion', editando != null && fila.dataset.idProducto === String(editando));
  }
  panelFormulario.classList.toggle('panel-editando', Boolean(editando));
}

function seleccionar(producto) {
  if (guardando) return;
  editando = producto?.idProducto;
  formulario.reset();
  porId('producto-titulo').textContent = producto ? 'Actualizar producto' : 'Agregar producto';
  formulario.querySelector('button[type="submit"]').textContent = producto ? 'Guardar cambios' : 'Guardar producto';
  porId('cancelar-producto').hidden = !producto;
  marcarFilaEditada();
  if (producto) {
    formulario.elements.nombre.value = producto.nombre;
    formulario.elements.precio.value = producto.precio;
    formulario.elements.nombre.focus();
  }
}

function filaProducto(producto) {
  const anterior = filas.get(producto.idProducto);
  if (anterior?.producto.nombre === producto.nombre && anterior.producto.precio === producto.precio) {
    return anterior.fila;
  }
  const editar = nodo('button', { type: 'button', 'aria-label': 'Actualizar ' + producto.nombre }, 'Editar');
  editar.addEventListener('click', () => seleccionar(producto));
  const fila = nodo('tr', { 'data-id-producto': String(producto.idProducto) },
    nodo('td', {}, producto.nombre),
    nodo('td', { class: 'numero' }, moneda(producto.precio)),
    nodo('td', { class: 'acciones-tabla' }, editar));
  filas.set(producto.idProducto, { producto, fila });
  return fila;
}

function renderizar() {
  const vigentes = new Set(catalogo.map((producto) => producto.idProducto));
  for (const [id, { fila }] of filas) {
    if (!vigentes.has(id)) {
      fila.remove();
      filas.delete(id);
    }
  }
  catalogo.forEach((producto, indice) => {
    const anterior = filas.get(producto.idProducto)?.fila;
    const fila = filaProducto(producto);
    if (anterior && anterior !== fila) anterior.replaceWith(fila);
    if (cuerpo.children[indice] !== fila) cuerpo.insertBefore(fila, cuerpo.children[indice] || null);
  });
  porId('productos-vacio').hidden = catalogo.length > 0;
  marcarFilaEditada();
}

async function cargar() {
  catalogo = await acceso('/api/productos');
  renderizar();
}

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  if (guardando) return;
  const datos = Object.fromEntries(new FormData(formulario));
  datos.nombre = datos.nombre.trim();
  const id = editando;
  const anterior = catalogo.find((producto) => producto.idProducto === id);
  guardando = true;
  const controles = [...formulario.elements];
  controles.forEach((control) => { control.disabled = true; });
  enviar(formulario, async () => {
    try {
      const producto = await acceso(id ? '/api/productos/' + id : '/api/productos',
        { metodo: id ? 'PUT' : 'POST', datos });
      guardando = false;
      seleccionar();
      guardando = true;
      const mensaje = id ? 'Producto actualizado.' : 'Producto agregado.';
      try {
        if (anterior?.nombre === producto.nombre) {
          catalogo = catalogo.map((item) => item.idProducto === id ? producto : item);
          renderizar();
        } else {
          await cargar();
        }
        estado(mensaje, 'exito');
      } catch (error) {
        estado(mensaje + ' No pudimos actualizar el catálogo. Recarga la página para verlo.', 'error');
      }
    } finally {
      guardando = false;
      controles.forEach((control) => { control.disabled = false; });
    }
  });
});

porId('cancelar-producto').addEventListener('click', () => seleccionar());

try {
  await cargar();
  estado();
} catch (error) {
  mostrarError(error);
}
