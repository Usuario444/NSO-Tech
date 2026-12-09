import {
  acceso, datosPreferencias, estado, mostrarError, porId, rutaCliente, enviar
} from './api.js';
import { prepararSelector } from './buscar-cliente.js';
import { comentariosPaginados } from './comentarios.js';

const seleccion = porId('cliente');
const resultado = porId('perfil');
const integrado = porId('ver-integrado');
let consulta;
const formularioComentario = porId('registrar-comentario');
const formularioPreferencias = porId('guardar-preferencias');
const cargarComentarios = comentariosPaginados(porId('comentarios'), porId('paginacion-comentarios'));

async function cargarPerfil() {
  consulta?.abort();
  consulta = null;
  resultado.hidden = true;
  integrado.hidden = true;
  const id = seleccion.value;
  cargarComentarios(null);
  if (!id) {
    estado();
    return;
  }
  const control = new AbortController();
  consulta = control;
  estado('Cargando información del cliente…');
  try {
    const perfil = await acceso('/api/clientes-info/' + encodeURIComponent(id) + '/resumen', { signal: control.signal });
    if (consulta !== control) return;
    const preferencias = porId('preferencias');
    preferencias.replaceChildren(...datosPreferencias(perfil.preferencias));
    formularioComentario.reset();
    formularioPreferencias.reset();
    if (perfil.preferencias) {
      formularioPreferencias.elements.idioma.value = perfil.preferencias.idioma;
      formularioPreferencias.elements.metodoPago.value = perfil.preferencias.metodoPago;
      formularioPreferencias.elements.notificaciones.value = String(perfil.preferencias.notificaciones);
    }
    preferencias.hidden = !perfil.preferencias;
    porId('preferencias-vacio').hidden = Boolean(perfil.preferencias);
    integrado.href = rutaCliente(id);
    integrado.hidden = false;
    resultado.hidden = false;
    await cargarComentarios(id);
    if (consulta !== control) return;
    estado();
  } catch (error) {
    if (consulta === control && error.name !== 'AbortError') mostrarError(error);
  }
}

seleccion.addEventListener('change', cargarPerfil);

try {
  await prepararSelector(seleccion, new URLSearchParams(location.search).get('id'));
  await cargarPerfil();
} catch (error) {
  mostrarError(error);
}

function guardar(formulario, recurso, metodo, datos, mensaje) {
  formulario.addEventListener('submit', (evento) => {
    evento.preventDefault();
    const id = seleccion.value;
    if (!id) return;
    enviar(formulario, async () => {
      await acceso('/api/clientes-info/' + encodeURIComponent(id) + '/' + recurso, {
        metodo, datos: datos(new FormData(formulario))
      });
      if (seleccion.value !== id) return;
      await cargarPerfil();
      if (seleccion.value === id && !resultado.hidden) estado(mensaje, 'exito');
    });
  });
}

guardar(formularioComentario, 'comentarios', 'POST', (datos) => ({
  texto: datos.get('texto').trim()
}), 'Comentario registrado.');

guardar(formularioPreferencias, 'preferencias', 'PUT', (datos) => ({
  idioma: datos.get('idioma').trim(),
  metodoPago: datos.get('metodoPago').trim(),
  notificaciones: datos.get('notificaciones') === 'true'
}), 'Preferencias actualizadas.');
