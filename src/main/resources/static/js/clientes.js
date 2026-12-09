import { acceso, estado, fecha, mostrarError, nodo, porId, rutaCliente } from './api.js';
import { paginacion } from './paginacion.js';

const filtro = porId('buscar');
const etiquetaFiltro = filtro.closest('.filtro');
const cabecera = etiquetaFiltro.closest('.panel-cabecera');
const panel = cabecera.closest('.panel');
const limpiar = nodo('button', { type: 'button', class: 'boton-limpiar', hidden: '' }, 'Limpiar');
const insignia = nodo('span', { class: 'insignia-filtro', hidden: '' });
etiquetaFiltro.append(limpiar);
cabecera.querySelector('h2').after(insignia);

const actualizarPaginacion = paginacion(cargar);
let pendiente;
let consulta;

function actualizarEstadoFiltro(termino, total) {
  const activo = termino.length > 0;
  cabecera.classList.toggle('filtro-activo', activo);
  limpiar.hidden = !activo;
  insignia.hidden = !activo;
  insignia.textContent = activo ? `${total} coincidencia${total === 1 ? '' : 's'}` : '';
}

async function cargar(pagina = 0) {
  consulta?.abort();
  consulta = new AbortController();
  const control = consulta;
  const termino = filtro.value.trim();
  const parametros = new URLSearchParams({ buscar: termino, pagina });
  panel.setAttribute('aria-busy', 'true');
  estado(termino ? `Buscando "${termino}"…` : 'Cargando clientes…');
  try {
    const resultado = await acceso('/api/clientes?' + parametros, { signal: control.signal });
    if (control !== consulta) return;
    porId('clientes').replaceChildren(...resultado.elementos.map((cliente) =>
      nodo('tr', {},
        nodo('td', {}, nodo('strong', {}, cliente.nombre), nodo('span', { class: 'secundario' },
          '#' + cliente.idCliente + ' · ' + fecha(cliente.fechaRegistro))),
        nodo('td', {}, cliente.email, nodo('span', { class: 'secundario' }, cliente.telefono || '')),
        nodo('td', {}, nodo('a', { href: rutaCliente(cliente.idCliente),
          'aria-label': 'Ver ficha de ' + cliente.nombre }, 'Ver ficha')))));
    porId('clientes-vacio').hidden = resultado.elementos.length > 0;
    actualizarPaginacion(resultado);
    actualizarEstadoFiltro(termino, resultado.total);
    estado();
  } catch (error) {
    if (error.name !== 'AbortError') mostrarError(error);
  } finally {
    if (control === consulta) panel.removeAttribute('aria-busy');
  }
}

function limpiarFiltro() {
  if (!filtro.value) return;
  clearTimeout(pendiente);
  filtro.value = '';
  filtro.focus();
  cargar();
}

filtro.addEventListener('input', () => {
  clearTimeout(pendiente);
  consulta?.abort();
  pendiente = setTimeout(() => cargar(), 250);
});
filtro.addEventListener('keydown', (evento) => {
  if (evento.key === 'Escape' && filtro.value) {
    evento.preventDefault();
    limpiarFiltro();
  }
});
limpiar.addEventListener('click', limpiarFiltro);

await cargar();
