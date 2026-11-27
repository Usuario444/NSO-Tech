import {
  acceso, comentario, datosPreferencias, detallePedido, estado, fecha, moneda, mostrarError, nodo, porId, rutaFeedback, seleccionarCliente
} from './api.js';

const formulario = porId('consulta');
const select = porId('cliente');
const resultado = porId('resultado');
let consulta;

function renderizar(perfil) {
  const { cliente, pedidos, comentarios, preferencias } = perfil;
  porId('cliente-nombre').textContent = cliente.nombre;
  porId('cliente-datos').textContent = [cliente.email, cliente.telefono, 'Registro: ' + fecha(cliente.fechaRegistro)]
    .filter(Boolean).join(' · ');
  porId('ver-comentarios').href = rutaFeedback(cliente.idCliente);
  porId('historico').textContent = moneda(perfil.totalHistoricoComprado);
  porId('compras').replaceChildren(...(pedidos.length
    ? pedidos.map((pedido) => detallePedido(pedido))
    : [nodo('p', { class: 'vacio' }, 'Este cliente aún no tiene pedidos.')]));
  porId('perfil-vacio').hidden = perfil.perfilMongoDisponible;
  porId('preferencias').replaceChildren(...datosPreferencias(preferencias));
  porId('tit-comentarios').hidden = !perfil.perfilMongoDisponible;
  porId('comentarios').replaceChildren(...(comentarios.length
    ? comentarios.toReversed().map(comentario)
    : perfil.perfilMongoDisponible ? [nodo('p', { class: 'vacio' }, 'Aún no hay comentarios.')] : []));
  resultado.hidden = false;
}

async function consultar(id) {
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
    const perfil = await acceso('/api/integracion/' + encodeURIComponent(id), { signal: control.signal });
    if (consulta !== control) return;
    renderizar(perfil);
    history.replaceState(null, '', '?id=' + encodeURIComponent(id));
    estado();
  } catch (error) {
    if (error.name !== 'AbortError') mostrarError(error);
  }
}

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  consultar(select.value);
});
select.addEventListener('change', () => {
  consulta?.abort();
  consulta = null;
  resultado.hidden = true;
  estado();
});

try {
  const clientes = await acceso('/api/clientes');
  const id = new URLSearchParams(location.search).get('id');
  seleccionarCliente(select, clientes, id);
  await consultar(id);
} catch (error) {
  mostrarError(error);
}
