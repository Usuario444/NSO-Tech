import {
  acceso, comentario, datosPreferencias, estado, mostrarError, nodo, porId, rutaCliente, seleccionarCliente
} from './api.js';

const seleccion = porId('cliente');
const resultado = porId('perfil');
const integrado = porId('ver-integrado');
let consulta;

async function cargarPerfil() {
  consulta?.abort();
  consulta = null;
  resultado.hidden = true;
  integrado.hidden = true;
  const id = seleccion.value;
  if (!id) {
    estado();
    return;
  }
  const control = new AbortController();
  consulta = control;
  estado('Cargando información del cliente…');
  try {
    const perfil = await acceso('/api/clientes-info/' + encodeURIComponent(id), { signal: control.signal });
    if (consulta !== control) return;
    const preferencias = porId('preferencias');
    preferencias.replaceChildren(...datosPreferencias(perfil.preferencias));
    preferencias.hidden = !perfil.preferencias;
    porId('preferencias-vacio').hidden = Boolean(perfil.preferencias);
    porId('comentarios').replaceChildren(...(perfil.comentarios.length
      ? perfil.comentarios.toReversed().map(comentario)
      : [nodo('p', { class: 'vacio' }, 'Aún no hay comentarios.')]));
    integrado.href = rutaCliente(id);
    integrado.hidden = false;
    resultado.hidden = false;
    estado();
  } catch (error) {
    if (consulta === control && error.name !== 'AbortError') mostrarError(error);
  }
}

seleccion.addEventListener('change', cargarPerfil);

try {
  seleccionarCliente(seleccion, await acceso('/api/clientes'), new URLSearchParams(location.search).get('id'));
  await cargarPerfil();
} catch (error) {
  mostrarError(error);
}
