import { acceso, comentario, nodo } from './api.js';

export function comentariosPaginados(contenedor, controles) {
  let control;
  let cliente;
  let actual = 0;
  const anterior = nodo('button', { type: 'button' }, 'Anterior');
  const texto = nodo('span', { 'aria-live': 'polite' });
  const siguiente = nodo('button', { type: 'button' }, 'Siguiente');
  controles.append(anterior, texto, siguiente);

  async function cargar(id, pagina = 0) {
    control?.abort();
    control = null;
    if (cliente !== id) {
      contenedor.replaceChildren();
      controles.hidden = true;
    }
    cliente = id;
    if (!id) return;
    const solicitud = new AbortController();
    control = solicitud;
    anterior.disabled = true;
    siguiente.disabled = true;
    try {
      const datos = await acceso('/api/clientes-info/' + encodeURIComponent(id) + '/comentarios?pagina=' + pagina,
        { signal: solicitud.signal });
      if (control !== solicitud) return;
      actual = datos.pagina;
      contenedor.replaceChildren(...(datos.elementos.length ? datos.elementos.map(comentario)
        : [nodo('p', { class: 'vacio' }, 'Aún no hay comentarios.')]));
      controles.hidden = datos.total === 0;
      anterior.disabled = actual === 0;
      siguiente.disabled = actual + 1 >= datos.paginas;
      texto.textContent = `Página ${actual + 1} de ${datos.paginas} · ${datos.total} comentarios`;
    } catch (error) {
      if (control === solicitud && error.name !== 'AbortError') {
        contenedor.replaceChildren(nodo('p', { class: 'estado', role: 'alert' },
          'No pudimos cargar los comentarios. Vuelve a consultar el cliente.'));
        controles.hidden = true;
      }
    }
  }
  anterior.addEventListener('click', () => cargar(cliente, actual - 1));
  siguiente.addEventListener('click', () => cargar(cliente, actual + 1));
  return cargar;
}
