(() => {
  const vista = document.querySelector('.vista');
  const escena = document.querySelector('.escena');
  const muestra = document.querySelector('.muestra');
  const control = document.querySelector('.control-movimiento');
  if (!vista || !escena || !muestra || !control) return;

  const movimientoReducido = window.matchMedia('(prefers-reduced-motion: reduce)');
  const punteroEscritorio = window.matchMedia('(min-width: 64rem) and (hover: hover) and (pointer: fine)');
  let pausado = false;
  let visible = true;
  let fotograma = 0;

  function restablecerGiro() {
    window.cancelAnimationFrame(fotograma);
    fotograma = 0;
    muestra.style.removeProperty('--giro-x');
    muestra.style.removeProperty('--giro-y');
  }

  function actualizarMovimiento() {
    control.hidden = movimientoReducido.matches;
    vista.classList.toggle('movimiento-pausado', pausado);
    vista.classList.toggle('movimiento-inactivo', !visible || document.hidden);
    if (pausado || movimientoReducido.matches || !punteroEscritorio.matches || !visible || document.hidden) {
      restablecerGiro();
    }
  }

  control.addEventListener('click', () => {
    pausado = !pausado;
    control.setAttribute('aria-pressed', String(pausado));
    control.querySelector('span').textContent = pausado ? 'Reanudar movimiento' : 'Pausar movimiento';
    actualizarMovimiento();
  });

  escena.addEventListener('pointermove', (evento) => {
    if (evento.pointerType === 'touch' || pausado || movimientoReducido.matches || !punteroEscritorio.matches || document.hidden || !visible) return;
    window.cancelAnimationFrame(fotograma);
    fotograma = window.requestAnimationFrame(() => {
      const limites = escena.getBoundingClientRect();
      const x = Math.max(0, Math.min(1, (evento.clientX - limites.left) / limites.width));
      const y = Math.max(0, Math.min(1, (evento.clientY - limites.top) / limites.height));
      muestra.style.setProperty('--giro-x', `${4 - (y - .5) * 6}deg`);
      muestra.style.setProperty('--giro-y', `${-7 + (x - .5) * 8}deg`);
      fotograma = 0;
    });
  });

  escena.addEventListener('pointerleave', restablecerGiro);
  escena.addEventListener('pointercancel', restablecerGiro);
  movimientoReducido.addEventListener('change', actualizarMovimiento);
  punteroEscritorio.addEventListener('change', actualizarMovimiento);
  document.addEventListener('visibilitychange', actualizarMovimiento);

  if ('IntersectionObserver' in window) {
    const observador = new IntersectionObserver(([entrada]) => {
      visible = entrada.isIntersecting;
      actualizarMovimiento();
    });
    observador.observe(escena);
  }

  vista.classList.add('movimiento-listo');
  actualizarMovimiento();
})();
