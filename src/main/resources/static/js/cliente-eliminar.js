import { acceso, estado, mostrarError, nodo, porId } from './api.js';

const id = new URLSearchParams(window.location.search).get('id');
const dialogo = porId('dialog-eliminar');
const abrir = porId('abrir-confirmacion');
const confirmar = porId('confirmar-eliminacion');
const cancelar = porId('cancelar-eliminacion');
let cliente;

if (!id || !/^\d+$/.test(id)) {
  estado('Elige un cliente de la lista para continuar.', 'error');
} else {
  try {
    cliente = await acceso('/api/clientes/' + encodeURIComponent(id));
    porId('datos-cliente').replaceChildren(
      nodo('p', {}, nodo('strong', {}, cliente.nombre), ' · #' + cliente.idCliente),
      nodo('p', {}, cliente.email));
    estado();
    abrir.disabled = false;
  } catch (error) {
    mostrarError(error);
  }
}

abrir.addEventListener('click', () => {
  if (cliente) dialogo.showModal();
});

cancelar.addEventListener('click', () => dialogo.close());

confirmar.addEventListener('click', async () => {
  if (!cliente) return;
  confirmar.disabled = true;
  cancelar.disabled = true;
  try {
    await acceso('/api/clientes/' + encodeURIComponent(id), { metodo: 'DELETE' });
    window.location.assign('/clientes.html?eliminado=1');
  } catch (error) {
    dialogo.close();
    mostrarError(error);
  } finally {
    confirmar.disabled = false;
    cancelar.disabled = false;
  }
});
