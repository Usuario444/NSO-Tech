import { acceso, enviar, estado, mostrarError, porId } from './api.js';

const formulario = porId('cliente-form');
const accesoForm = porId('acceso-form');
const id = new URLSearchParams(window.location.search).get('id');

if (!id || !/^\d+$/.test(id)) {
  estado('Selecciona un cliente desde el directorio.', 'error');
  formulario.querySelector('button[type="submit"]').disabled = true;
} else {
  try {
    const cliente = await acceso('/api/clientes/' + encodeURIComponent(id));
    for (const nombre of ['nombre', 'email', 'telefono']) {
      formulario.elements[nombre].value = cliente[nombre] ?? '';
    }
    estado('Editando a ' + cliente.nombre + ' (#' + cliente.idCliente + ').');
    porId('acceso-cliente').hidden = false;
  } catch (error) {
    mostrarError(error);
    formulario.querySelector('button[type="submit"]').disabled = true;
  }
}

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  if (!id || !/^\d+$/.test(id)) return;
  enviar(formulario, async () => {
    const datos = Object.fromEntries([...new FormData(formulario)]
      .map(([nombre, valor]) => [nombre, valor.trim()]));
    await acceso('/api/clientes/' + encodeURIComponent(id), { metodo: 'PUT', datos });
    estado('Cliente actualizado.', 'exito');
  });
});

accesoForm.addEventListener('submit', (evento) => {
  evento.preventDefault();
  enviar(accesoForm, async () => {
    const clave = accesoForm.elements.clave.value;
    if (new TextEncoder().encode(clave).length > 72) {
      throw new Error('Usa una contraseña más corta.');
    }
    await acceso('/api/clientes/' + encodeURIComponent(id) + '/acceso', { metodo: 'POST', datos: { clave } });
    accesoForm.reset();
    porId('acceso-cliente').hidden = true;
    estado('Acceso al portal habilitado.', 'exito');
  });
});
