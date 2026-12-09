import { porId } from './api.js';

export function paginacion(cargar) {
  const nav = porId('paginacion');
  const anterior = porId('anterior');
  const siguiente = porId('siguiente');
  let paginaActual = 0;

  anterior.addEventListener('click', () => cargar(paginaActual - 1));
  siguiente.addEventListener('click', () => cargar(paginaActual + 1));

  return ({ pagina, paginas, total }) => {
    paginaActual = pagina;
    nav.hidden = total === 0;
    anterior.disabled = pagina === 0;
    siguiente.disabled = pagina + 1 >= paginas;
    porId('pagina-actual').textContent = `Página ${pagina + 1} de ${paginas} · ${total} resultados`;
  };
}
