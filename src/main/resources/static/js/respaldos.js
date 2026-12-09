import { acceso, nodo, porId } from './api.js';

const exportar = porId('exportar-respaldo');
const restaurar = porId('restaurar-nube');
const formulario = porId('restaurar-respaldo');
const entrada = formulario.elements.archivo;
const estado = porId('estado-respaldos');
const resultado = porId('resultado-respaldo');
let disponible = { exportar: false, restaurar: false };
let ocupado = false;

function mensaje(texto, error = false) {
  estado.textContent = texto;
  if (error) estado.dataset.tipo = 'error';
  else delete estado.dataset.tipo;
}

function controles() {
  exportar.disabled = ocupado || !disponible.exportar;
  restaurar.disabled = entrada.disabled = ocupado || !disponible.restaurar;
}

async function ejecutar(texto, accion) {
  if (ocupado) return;
  ocupado = true;
  controles();
  mensaje(texto);
  try {
    await accion();
  } catch (error) {
    mensaje(error.message, true);
  } finally {
    ocupado = false;
    controles();
  }
}

async function enviar(ruta, datos) {
  const csrf = await acceso('/api/csrf');
  const respuesta = await fetch('/api/respaldos/' + ruta, {
    method: 'POST', headers: { [csrf.cabecera]: csrf.token }, body: datos
  });
  if (respuesta.redirected && respuesta.url.includes('/login.html')) {
    location.assign('/login.html');
    throw new Error('Inicia sesión nuevamente para continuar.');
  }
  if (!respuesta.ok) {
    const error = await respuesta.json().catch(() => ({}));
    throw new Error(respuesta.status === 413 ? 'El ZIP supera los 100 MB.'
      : error.detail || 'No se pudo completar la operación.');
  }
  return respuesta;
}

exportar.addEventListener('click', () => ejecutar('Generando el respaldo de ambos motores…', async () => {
  const respuesta = await enviar('exportar');
  const vista = URL.createObjectURL(await respuesta.blob());
  const nombre = respuesta.headers.get('Content-Disposition')?.match(/filename=(nso-tech-[0-9TZ-]+[.]zip)/)?.[1];
  const descarga = nodo('a', { href: vista, download: nombre || 'nso-tech-respaldo.zip' });
  document.body.append(descarga);
  descarga.click();
  descarga.remove();
  setTimeout(() => URL.revokeObjectURL(vista), 1000);
  mensaje('Respaldo completo descargado.');
}));

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  const archivo = entrada.files[0];
  if (!archivo) return;
  if (archivo.size > 100 * 1024 * 1024) {
    mensaje('El ZIP supera los 100 MB.', true);
    return;
  }
  const datos = new FormData();
  datos.set('archivo', archivo);
  resultado.hidden = true;
  ejecutar('Restaurando en Supabase y Atlas…', async () => {
    const respuesta = await enviar('restaurar', datos);
    const datosRestaurados = await respuesta.json();
    const { base, postgres, perfilesMongo } = datosRestaurados;
    const filas = [
      ['Clientes', postgres.clientes], ['Productos', postgres.productos],
      ['Pedidos', postgres.pedidos], ['Detalles de pedido', postgres.detalle_pedido],
      ['Perfiles de MongoDB', perfilesMongo]
    ];
    porId('base-restaurada').textContent = base;
    porId('conteos-respaldo').replaceChildren(...filas.flatMap(([nombre, total]) =>
      [nodo('dt', {}, nombre), nodo('dd', {}, String(total))]));
    resultado.hidden = false;
    formulario.reset();
    mensaje('Datos recuperados en Supabase y Atlas.');
  });
});

try {
  disponible = await acceso('/api/respaldos');
  controles();
  if (!disponible.exportar && !disponible.restaurar) mensaje('El respaldo y la restauración requieren una conexión a Supabase y Atlas y credenciales de mantenimiento.');
  else if (!disponible.exportar) mensaje('Falta configurar la cuenta de respaldo del origen.');
  else if (!disponible.restaurar) mensaje('Faltan las credenciales de mantenimiento para este destino.');
} catch (error) {
  mensaje(error.message, true);
}
