import { acceso, comentario, detallePedido, enviar, estado, mostrarError, nodo, porId } from '../js/api.js';

const comentarioForm = porId('comentario-form');
const preferenciasForm = porId('preferencias-form');
const comentarios = porId('comentarios');
const sinComentarios = porId('comentarios-vacio');
const tema = porId('tema-comentario');
const enlaces = [...porId('menu-cliente').querySelectorAll('a')];

function mostrarSeccion() {
  const activa = enlaces.find((enlace) => enlace.hash === location.hash) ?? enlaces[0];
  for (const enlace of enlaces) {
    const visible = enlace === activa;
    porId(enlace.hash.slice(1)).hidden = !visible;
    if (visible) enlace.setAttribute('aria-current', 'location');
    else enlace.removeAttribute('aria-current');
  }
}

window.addEventListener('hashchange', () => {
  if (location.hash !== '#contenido') mostrarSeccion();
});
mostrarSeccion();

comentarioForm.addEventListener('submit', (evento) => {
  evento.preventDefault();
  enviar(comentarioForm, async () => {
    const texto = comentarioForm.elements.texto.value.trim();
    const idPedido = tema.value ? Number(tema.value) : null;
    const nuevo = await acceso('/api/mi-perfil/comentarios', { metodo: 'POST', datos: { texto, idPedido } });
    comentarios.prepend(comentario(nuevo));
    sinComentarios.hidden = true;
    if (tema.value === String(idPedido ?? '') && comentarioForm.elements.texto.value.trim() === texto) {
      comentarioForm.reset();
    }
    estado('Comentario publicado.', 'exito');
  });
});

function mostrarPreferencias(preferencias) {
  preferenciasForm.elements.idioma.value = preferencias?.idioma ?? '';
  preferenciasForm.elements.metodoPago.value = preferencias?.metodoPago ?? '';
  preferenciasForm.elements.notificaciones.checked = preferencias?.notificaciones ?? false;
}

preferenciasForm.addEventListener('submit', (evento) => {
  evento.preventDefault();
  enviar(preferenciasForm, async () => {
    const { idioma, metodoPago, notificaciones } = preferenciasForm.elements;
    const datos = { idioma: idioma.value.trim(), metodoPago: metodoPago.value.trim(), notificaciones: notificaciones.checked };
    const guardadas = await acceso('/api/mi-perfil/preferencias', { metodo: 'PUT', datos });
    mostrarPreferencias(guardadas);
    estado('Preferencias guardadas.', 'exito');
  });
});

function mostrarCompras(pedidos, puedeComentar) {
  const mensaje = porId('estado-compras');
  mensaje.hidden = pedidos.length > 0;
  mensaje.textContent = pedidos.length ? '' : 'Todavía no tienes pedidos registrados.';

  porId('mis-pedidos').replaceChildren(...pedidos.map((pedido) => {
    const etiqueta = 'Pedido #' + pedido.idPedido;
    const detalle = detallePedido(pedido);
    tema.append(nodo('option', { value: pedido.idPedido }, etiqueta));
    if (puedeComentar) {
      const boton = nodo('button', { type: 'button' }, 'Comentar ' + etiqueta.toLowerCase());
      boton.addEventListener('click', () => {
        tema.value = String(pedido.idPedido);
        location.hash = '#mis-comentarios';
        mostrarSeccion();
        comentarioForm.elements.texto.focus();
      });
      detalle.append(nodo('div', { class: 'acciones-compra' }, boton));
    }
    return detalle;
  }));
}

const [resultadoPerfil, resultadoCompras] = await Promise.allSettled([
  acceso('/api/mi-perfil'), acceso('/api/mi-perfil/pedidos')
]);
if (resultadoPerfil.status === 'fulfilled') {
  const perfil = resultadoPerfil.value;
  mostrarPreferencias(perfil.preferencias);
  comentarios.replaceChildren(...perfil.comentarios.toReversed().map(comentario));
  sinComentarios.hidden = perfil.comentarios.length > 0;
  porId('contenido-comentarios').hidden = false;
  preferenciasForm.hidden = false;
  estado();
} else {
  mostrarError(resultadoPerfil.reason);
}
if (resultadoCompras.status === 'fulfilled') {
  mostrarCompras(resultadoCompras.value, resultadoPerfil.status === 'fulfilled');
} else {
  porId('estado-compras').textContent = 'No pudimos cargar tus compras. Recarga la página para reintentar.';
}
