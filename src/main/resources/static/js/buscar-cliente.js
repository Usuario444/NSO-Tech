import { acceso, mostrarError, porId, seleccionarCliente } from './api.js';

export async function prepararSelector(select, id) {
  const filtro = porId('buscar-cliente');
  const resumen = porId('resultados-busqueda');
  const inicial = id ? await acceso('/api/clientes/' + encodeURIComponent(id)) : null;
  let consulta;
  let pendiente;

  async function cargar() {
    consulta?.abort();
    consulta = new AbortController();
    const control = consulta;
    const termino = filtro.value.trim();
    const parametros = new URLSearchParams({ buscar: termino });
    select.setAttribute('aria-busy', 'true');
    try {
      const { elementos } = await acceso('/api/clientes?' + parametros, { signal: control.signal });
      if (consulta !== control) return;
      const actual = select.value || id;
      if (inicial && actual === id && !elementos.some((cliente) => cliente.idCliente === inicial.idCliente)) {
        elementos.unshift(inicial);
      }
      seleccionarCliente(select, elementos, actual);
      if (!termino && elementos.length) {
        resumen.textContent = '';
      } else {
        resumen.textContent = elementos.length
          ? `${elementos.length} cliente${elementos.length === 1 ? '' : 's'} disponible${elementos.length === 1 ? '' : 's'}. Elige uno de la lista.`
          : 'No hay clientes que coincidan.';
      }
      if (select.value !== actual && actual) select.dispatchEvent(new Event('change'));
    } finally {
      if (consulta === control) select.removeAttribute('aria-busy');
    }
  }

  filtro.addEventListener('input', () => {
    consulta?.abort();
    clearTimeout(pendiente);
    pendiente = setTimeout(() => cargar().catch((error) => {
      if (error.name !== 'AbortError') mostrarError(error);
    }), 250);
  });
  filtro.addEventListener('keydown', (evento) => {
    if (evento.key === 'Escape' && filtro.value) {
      evento.preventDefault();
      clearTimeout(pendiente);
      filtro.value = '';
      cargar().catch((error) => {
        if (error.name !== 'AbortError') mostrarError(error);
      });
    }
  });
  await cargar();
}
