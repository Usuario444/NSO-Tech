const soles = new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN' });
const dia = new Intl.DateTimeFormat('es-PE', { dateStyle: 'medium', timeZone: 'UTC' });
const hora = new Intl.DateTimeFormat('es-PE', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'America/Lima' });

export const porId = (id) => document.getElementById(id);
export const moneda = (valor) => soles.format(valor);
export const fecha = (valor) => dia.format(new Date(valor + 'T00:00:00Z'));
export const fechaHora = (valor) => hora.format(new Date(valor));
export const rutaCliente = (id) => '/consulta-integrada.html?id=' + encodeURIComponent(id);
export const rutaFeedback = (id) => '/feedback.html?id=' + encodeURIComponent(id);

export function nodo(etiqueta, atributos = {}, ...hijos) {
  const resultado = document.createElement(etiqueta);
  for (const [nombre, valor] of Object.entries(atributos)) {
    resultado.setAttribute(nombre, valor);
  }
  resultado.append(...hijos);
  return resultado;
}

export function estado(texto = '', tipo) {
  const salida = porId('estado');
  salida.textContent = texto;
  if (tipo) {
    salida.dataset.tipo = tipo;
  } else {
    delete salida.dataset.tipo;
  }
}

export function mostrarError(error) {
  estado(error.message || 'Ocurrió un problema. Inténtalo de nuevo.', 'error');
}

export async function acceso(ruta, opciones = {}) {
  const { metodo = 'GET', datos, signal } = opciones;
  const headers = { Accept: 'application/json, application/problem+json' };
  if (metodo !== 'GET') {
    const csrf = await acceso('/api/csrf');
    headers[csrf.cabecera] = csrf.token;
    headers['Content-Type'] = 'application/json';
  }
  let respuesta;
  try {
    respuesta = await fetch(ruta, { method: metodo, headers, body: JSON.stringify(datos), signal });
  } catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new Error('No pudimos conectar. Revisa tu conexión e inténtalo de nuevo.');
  }
  if (respuesta.status === 401 || (respuesta.redirected && respuesta.url.includes('/login.html'))) {
    window.location.assign(location.pathname.startsWith('/portal/') ? '/portal/ingresar.html' : '/login.html');
    throw new Error('Inicia sesión nuevamente para continuar.');
  }
  const cuerpo = respuesta.headers.get('Content-Type')?.includes('json') ? await respuesta.json() : null;
  if (!respuesta.ok) {
    const detalle = typeof cuerpo?.detail === 'string' ? cuerpo.detail.toLocaleLowerCase('es-PE') : '';
    const erroresFormulario = Array.isArray(cuerpo?.campos) ? cuerpo.campos.join(' ') : '';
    const mensaje = respuesta.status === 400
      ? erroresFormulario || 'Revisa los datos e inténtalo de nuevo.'
      : respuesta.status === 403
        ? 'No pudimos validar tu sesión. Recarga la página e inténtalo de nuevo.'
        : respuesta.status === 404
          ? 'No encontramos esa información. Actualiza la página e inténtalo de nuevo.'
          : respuesta.status === 409 && detalle.includes('correo')
            ? 'Ese correo ya está registrado. Prueba con otro.'
            : respuesta.status === 409 && detalle.includes('ya tiene acceso')
              ? 'Este cliente ya tiene acceso al portal.'
            : respuesta.status === 409
              ? 'No se pudo guardar porque esa información ya existe o tiene elementos asociados.'
              : respuesta.status >= 500
                ? 'Ocurrió un problema. Inténtalo de nuevo más tarde.'
                : 'No se pudo completar la acción. Inténtalo de nuevo.';
    throw new Error(mensaje);
  }
  return cuerpo;
}

export async function enviar(formulario, accion) {
  const boton = formulario.querySelector('button[type="submit"]');
  boton.disabled = true;
  try {
    await accion();
  } catch (error) {
    mostrarError(error);
  } finally {
    boton.disabled = false;
  }
}

export function seleccionarCliente(campo, clientes, id) {
  campo.replaceChildren(nodo('option', { value: '' }, 'Selecciona un cliente'),
    ...clientes.map((cliente) => nodo('option', { value: cliente.idCliente }, cliente.nombre + ' · #' + cliente.idCliente)));
  if (id && clientes.some((cliente) => String(cliente.idCliente) === String(id))) campo.value = id;
}

export function comentario(item) {
  const tema = item.idPedido == null ? 'Comentario general' : 'Pedido #' + item.idPedido;
  return nodo('article', { class: 'comentario' },
    nodo('strong', { class: 'comentario-tema' }, tema),
    nodo('time', { datetime: item.fecha }, fechaHora(item.fecha)), nodo('p', {}, item.texto));
}

export function datosPreferencias(preferencias) {
  if (!preferencias) return [];
  return [
    nodo('dt', {}, 'Idioma'), nodo('dd', {}, preferencias.idioma),
    nodo('dt', {}, 'Método de pago'), nodo('dd', {}, preferencias.metodoPago),
    nodo('dt', {}, 'Notificaciones'), nodo('dd', {}, preferencias.notificaciones ? 'Sí' : 'No')
  ];
}

export function detallePedido(pedido, contexto = '') {
  const etiquetas = ['Producto', 'Cant.', 'Precio', 'Subtotal'];
  const filas = pedido.detalles.map((item) => nodo('tr', {},
    nodo('td', {}, item.producto), nodo('td', { class: 'numero' }, String(item.cantidad)),
    nodo('td', { class: 'numero' }, moneda(item.precioUnitario)), nodo('td', { class: 'numero' }, moneda(item.subtotal))));
  return nodo('details', {},
    nodo('summary', {}, 'Pedido #' + pedido.idPedido + ' · ' + fecha(pedido.fechaPedido),
      nodo('strong', { class: 'numero' }, moneda(pedido.total)),
      contexto ? nodo('span', { class: 'secundario' }, contexto) : ''),
    nodo('div', { class: 'tabla-scroll' }, nodo('table', {},
      nodo('thead', {}, nodo('tr', {}, ...etiquetas.map((titulo) => nodo('th', { scope: 'col' }, titulo)))),
      nodo('tbody', {}, ...filas))));
}

porId('salir')?.addEventListener('click', async () => {
  try {
    const { parametro, token } = await acceso('/api/csrf');
    const formulario = nodo('form', { method: 'post', action: '/logout', hidden: '' },
      nodo('input', { type: 'hidden', name: parametro, value: token }));
    document.body.append(formulario);
    formulario.submit();
  } catch (error) {
    mostrarError(error);
  }
});
