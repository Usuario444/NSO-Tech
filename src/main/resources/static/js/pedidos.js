import { acceso, detallePedido, estado, mostrarError, nodo, porId } from './api.js';
import { paginacion } from './paginacion.js';

const actualizarPaginacion = paginacion(cargar);
const formulario = porId('filtros');
const campoId = porId('id-cliente');
const lista = porId('pedidos');
const panel = lista.closest('.panel');
const cabecera = panel.querySelector('.panel-cabecera');
const insignia = nodo('span', { class: 'insignia-filtro', hidden: '' });
const limpiar = nodo('button', { type: 'button', class: 'boton-limpiar', hidden: '' }, 'Ver todos');
cabecera.append(insignia);
formulario.append(limpiar);

let idCliente = new URLSearchParams(location.search).get('idCliente') || '';
let consulta;
campoId.value = idCliente;

function actualizarEstadoFiltro(total) {
  const activo = Boolean(idCliente);
  cabecera.classList.toggle('filtro-activo', activo);
  limpiar.hidden = !activo;
  insignia.hidden = !activo;
  insignia.textContent = activo ? `Cliente #${idCliente} · ${total} pedido${total === 1 ? '' : 's'}` : '';
}

async function cargar(pagina = 0) {
  consulta?.abort();
  consulta = new AbortController();
  const control = consulta;
  const parametros = new URLSearchParams({ pagina });
  if (idCliente) parametros.set('idCliente', idCliente);
  panel.setAttribute('aria-busy', 'true');
  estado(idCliente ? `Buscando pedidos del cliente #${idCliente}…` : 'Cargando pedidos…');
  try {
    const resultado = await acceso('/api/pedidos?' + parametros, { signal: control.signal });
    if (control !== consulta) return;
    lista.replaceChildren(...(resultado.elementos.length
      ? resultado.elementos.map((pedido) => detallePedido(pedido, 'Cliente #' + pedido.idCliente))
      : [nodo('p', { class: 'vacio' }, idCliente ? 'Este cliente aún no tiene pedidos.' : 'No hay pedidos registrados.')]));
    actualizarPaginacion(resultado);
    actualizarEstadoFiltro(resultado.total);
    estado();
  } catch (error) {
    if (error.name === 'AbortError') return;
    if (error.estado === 404 && idCliente) {
      lista.replaceChildren(nodo('p', { class: 'vacio' }, `No existe un cliente con ID #${idCliente}.`));
      actualizarPaginacion({ pagina: 0, paginas: 1, total: 0 });
      cabecera.classList.remove('filtro-activo');
      insignia.hidden = true;
      insignia.textContent = '';
      limpiar.hidden = false;
      estado(`El cliente #${idCliente} no existe.`, 'error');
      return;
    }
    limpiar.hidden = !idCliente;
    mostrarError(error);
  } finally {
    if (control === consulta) panel.removeAttribute('aria-busy');
  }
}

function limpiarFiltro() {
  idCliente = '';
  campoId.value = '';
  campoId.focus();
  cargar();
}

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  idCliente = campoId.value.trim();
  cargar();
});
campoId.addEventListener('keydown', (evento) => {
  if (evento.key === 'Escape' && (campoId.value || idCliente)) {
    evento.preventDefault();
    limpiarFiltro();
  }
});
limpiar.addEventListener('click', limpiarFiltro);

await cargar();
