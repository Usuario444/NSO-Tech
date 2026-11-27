import { acceso, estado, mostrarError, nodo, porId } from './api.js';

if (new URLSearchParams(location.search).has('error')) {
  estado('No pudimos iniciar sesión. Revisa tus datos e inténtalo de nuevo.', 'error');
}

try {
  const formulario = porId('login-form');
  const { parametro, token } = await acceso('/api/csrf');
  formulario.append(nodo('input', { type: 'hidden', name: parametro, value: token }));
  formulario.querySelector('button').disabled = false;
} catch (error) {
  mostrarError(error);
}
