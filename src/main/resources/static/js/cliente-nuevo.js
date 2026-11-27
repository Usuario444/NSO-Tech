import { acceso, enviar, estado, porId } from './api.js';

const formulario = porId('cliente-form');

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  enviar(formulario, async () => {
    const datos = Object.fromEntries([...new FormData(formulario)]
      .map(([nombre, valor]) => [nombre, valor.trim()]));
    const cliente = await acceso('/api/clientes', { metodo: 'POST', datos });
    formulario.reset();
    estado('Cliente #' + cliente.idCliente + ' registrado.', 'exito');
  });
});

