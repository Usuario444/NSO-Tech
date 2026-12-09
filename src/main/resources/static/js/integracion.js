import {
  acceso, datosPreferencias, detallePedido, estado, fecha, moneda, mostrarError, nodo, porId, rutaFeedback
} from './api.js';
import { prepararSelector } from './buscar-cliente.js';
import { paginacion } from './paginacion.js';
import { comentariosPaginados } from './comentarios.js';

const formulario = porId('consulta');
const select = porId('cliente');
const resultado = porId('resultado');
let consulta;
let clienteActual;
const actualizarPaginacion = paginacion((pagina) => consultar(clienteActual, pagina, true));
const cargarComentarios = comentariosPaginados(porId('comentarios'), porId('paginacion-comentarios'));

function renderizarPedidos(pedidos) {
  porId('compras').replaceChildren(...(pedidos.elementos.length
    ? pedidos.elementos.map((pedido) => detallePedido(pedido))
    : [nodo('p', { class: 'vacio' }, 'Este cliente aún no tiene pedidos.')]));
  actualizarPaginacion(pedidos);
}

function renderizar(perfil) {
  const { cliente, pedidos, preferencias } = perfil;
  porId('cliente-nombre').textContent = cliente.nombre;
  porId('cliente-datos').textContent = ['Cliente #' + cliente.idCliente, cliente.email, cliente.telefono, 'Registro: ' + fecha(cliente.fechaRegistro)]
    .filter(Boolean).join(' · ');
  porId('ver-comentarios').href = rutaFeedback(cliente.idCliente);
  porId('historico').textContent = 'Total histórico ' + moneda(perfil.totalHistoricoComprado);
  renderizarPedidos(pedidos);
  porId('perfil-vacio').hidden = perfil.perfilMongoDisponible;
  porId('preferencias').replaceChildren(...datosPreferencias(preferencias));
  porId('tit-comentarios').hidden = !perfil.perfilMongoDisponible;
  resultado.hidden = false;
}

async function consultar(id, pagina = 0, soloPedidos = false) {
  consulta?.abort();
  resultado.hidden = true;
  if (!id) {
    estado();
    return;
  }
  const control = new AbortController();
  consulta = control;
  estado('Cargando información del cliente…');
  try {
    const perfil = await acceso('/api/integracion/' + encodeURIComponent(id)
      + (soloPedidos ? '/pedidos?pagina=' + pagina : '?resumen=true&pagina=' + pagina), { signal: control.signal });
    if (consulta !== control) return;
    clienteActual = id;
    if (soloPedidos) {
      renderizarPedidos(perfil);
      resultado.hidden = false;
    } else {
      renderizar(perfil);
      await cargarComentarios(id);
    }
    if (consulta !== control) return;
    history.replaceState(null, '', '?id=' + encodeURIComponent(id));
    if (consulta === control) estado();
  } catch (error) {
    if (consulta === control && error.name !== 'AbortError') mostrarError(error);
  }
}

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  consultar(select.value);
});
select.addEventListener('change', () => {
  consulta?.abort();
  consulta = null;
  cargarComentarios(null);
  clienteActual = null;
  resultado.hidden = true;
  estado();
});

try {
  const id = new URLSearchParams(location.search).get('id');
  await prepararSelector(select, id);
  await consultar(id);
} catch (error) {
  mostrarError(error);
}
