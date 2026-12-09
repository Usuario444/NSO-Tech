import { porId } from './api.js';

const enlaces = [
  { ruta: '/panel.html', etiqueta: 'Panel de control', icono: 'M3 10.5 12 3l9 7.5M5 9v11h14V9M9 20v-6h6v6' },
  { ruta: '/clientes.html', etiqueta: 'Clientes', icono: 'M16 20v-1.5a4.5 4.5 0 0 0-4.5-4.5h-4A4.5 4.5 0 0 0 3 18.5V20m6.5-9a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm6-7.5a4 4 0 0 1 0 7.7m2 3.1a4.5 4.5 0 0 1 3.5 4.4V20' },
  { ruta: '/productos.html', etiqueta: 'Productos', icono: 'M4 7.5 12 3l8 4.5v9L12 21l-8-4.5v-9ZM4 7.5l8 4.5m8-4.5-8 4.5m0 0V21m-4-11 8-4.5' },
  { ruta: '/pedidos.html', etiqueta: 'Pedidos', icono: 'M5 4h14v17l-7-4-7 4V4Zm4 5h6m-6 4h6' },
  { ruta: '/feedback.html', etiqueta: 'Comentarios y preferencias', icono: 'M4 5h16v12H9l-5 4V5Zm4 4h8m-8 4h5' },
  { ruta: '/consulta-integrada.html', etiqueta: 'Consultas y reportes', icono: 'M4 19V5m0 14h17M8 15l3-4 3 2 5-7' }
];

let actual = location.pathname;
if (actual.startsWith('/cliente-')) actual = '/clientes.html';
const principal = porId('principal');

principal.replaceChildren(...enlaces.map(({ ruta, etiqueta, icono }) => {
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  for (const [atributo, valor] of Object.entries({
    viewBox: '0 0 24 24',
    fill: 'none',
    stroke: 'currentColor',
    'stroke-width': '1.7',
    'stroke-linecap': 'round',
    'stroke-linejoin': 'round',
    'aria-hidden': 'true',
    focusable: 'false'
  })) svg.setAttribute(atributo, valor);
  const path = document.createElementNS('http://www.w3.org/2000/svg', 'path');
  path.setAttribute('d', icono);
  svg.append(path);
  const link = document.createElement('a');
  link.href = ruta;
  link.append(svg, document.createTextNode(etiqueta));
  if (actual === ruta) link.setAttribute('aria-current', 'page');
  return link;
}));
