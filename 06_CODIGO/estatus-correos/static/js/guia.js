/* Guía paso a paso del sistema.
   El paso actual viaja en la dirección (?guia=N, y &r=interaccion para el recorrido de los dos perfiles),
   así funciona entre pantallas sin guardar nada en el navegador. */
(function () {
  const params = new URLSearchParams(location.search);
  const iniciar = location.pathname === '/guia' && params.get('iniciar') === '1';
  const n = iniciar ? '0' : params.get('guia');
  if (n === null) return;
  const recorrido = params.get('r') || params.get('recorrido') || '';

  const token = (document.querySelector('meta[name=csrf-token]') || {}).content || '';
  const urlPasos = '/guia/pasos.json' + (recorrido ? '?recorrido=' + encodeURIComponent(recorrido) : '');
  fetch(urlPasos, { credentials: 'same-origin' }).then(r => r.json()).then(datos => {
    const pasos = datos.pasos || [];
    if (!pasos.length) return;
    let i = parseInt(n, 10);
    if (isNaN(i) || i < 0) i = 0;
    if (i >= pasos.length) i = pasos.length - 1;
    const paso = pasos[i];
    // en la demostración, cada paso se ve con el perfil que le corresponde
    if (paso.rol && datos.rol && paso.rol !== datos.rol) {
      location.replace('/demostracion/perfil/' + paso.rol + '?siguiente=' + encodeURIComponent(urlPaso(paso, i)));
      return;
    }
    const rutaActual = location.pathname.replace(/\/$/, '') || '/';
    const rutaPaso = paso.ruta.split('?')[0].replace(/\/$/, '') || '/';
    const consulta = (paso.ruta.split('?')[1] || '');
    if (rutaActual !== rutaPaso || (consulta && !decodeURIComponent(location.search).includes(consulta))) {
      location.replace(urlPaso(paso, i)); return;
    }
    mostrar(pasos, i, datos.opiniones || {});
  }).catch(() => {});

  function urlPaso(p, i) {
    return p.ruta + (p.ruta.includes('?') ? '&' : '?') + 'guia=' + i + (recorrido ? '&r=' + recorrido : '');
  }

  function mostrar(pasos, i, opiniones) {
    const p = pasos[i];
    const objetivo = document.querySelector(p.sel) || document.querySelector('main h1');
    if (objetivo) {
      objetivo.scrollIntoView({ block: 'center', behavior: 'instant' });
      objetivo.classList.add('guia-resaltado');
    }
    const caja = document.createElement('div');
    caja.className = 'guia-caja' + (p.rol ? ' guia-' + p.rol : '');
    caja.setAttribute('role', 'dialog');
    caja.setAttribute('aria-label', 'Guía del sistema');
    const ops = (Array.isArray(opiniones) ? opiniones : Object.entries(opiniones)).map(([k, v]) =>
      `<button type="button" class="guia-op guia-op-${k}" data-op="${k}">${v}</button>`).join('');
    const evaluar = !recorrido && p.pantalla !== 'fin';
    const hecho = params.get('hecho') === '1';
    caja.innerHTML = `
      <div class="guia-cab"><span class="guia-num">${p.rol ? `<span class="guia-rol">${p.rol === 'jefe' ? 'Jefe de área' : 'Operativo'}</span> ` : ''}Paso ${i + 1} de ${pasos.length}</span>
        <button type="button" class="guia-x" aria-label="Salir de la guía" title="Salir de la guía">×</button></div>
      <h3></h3><p class="guia-texto"></p>
      ${p.accion ? `<div class="guia-accion">${hecho ? '<span class="guia-hecho">✔ Hecho. Así quedó.</span>'
        : `<button type="button" class="btn peq guia-hacer"></button><span class="guia-msg" aria-live="polite"></span>`}</div>` : ''}
      ${evaluar ? `<div class="guia-eval"><span>¿Esta función es…</span><div class="guia-ops">${ops}</div>
        <textarea rows="2" placeholder="Comentario o mejora (opcional)"></textarea><div class="guia-gracias" hidden>Opinión guardada ✔</div></div>` : ''}
      <div class="guia-nav">
        <button type="button" class="btn sec peq guia-ant" ${i === 0 ? 'disabled' : ''}>← Anterior</button>
        <button type="button" class="btn peq guia-sig">${i === pasos.length - 1 ? 'Terminar' : 'Siguiente →'}</button>
      </div>`;
    caja.querySelector('h3').textContent = p.titulo;
    caja.querySelector('.guia-texto').textContent = p.texto;
    const hacer = caja.querySelector('.guia-hacer');
    if (hacer) hacer.textContent = p.boton || 'Hacer este paso';
    document.body.appendChild(caja);
    colocar(caja, objetivo);
    window.addEventListener('resize', () => colocar(caja, objetivo));

    const salir = () => { caja.remove(); if (objetivo) objetivo.classList.remove('guia-resaltado');
      history.replaceState(null, '', location.pathname); };
    caja.querySelector('.guia-x').onclick = salir;
    document.addEventListener('keydown', e => { if (e.key === 'Escape') salir(); });
    caja.querySelector('.guia-ant').onclick = () => { location.href = urlPaso(pasos[i - 1], i - 1); };
    caja.querySelector('.guia-sig').onclick = () => {
      if (i === pasos.length - 1) { salir(); return; }
      location.href = urlPaso(pasos[i + 1], i + 1);
    };
    if (hacer) hacer.onclick = () => {
      hacer.disabled = true; caja.querySelector('.guia-msg').textContent = 'Trabajando…';
      fetch('/demostracion/accion/' + p.accion, { method: 'POST', credentials: 'same-origin',
        headers: { 'X-CSRF-Token': token } })
        .then(r => { if (!r.ok) throw new Error(); return r.json(); })
        .then(() => { location.replace(urlPaso(p, i) + '&hecho=1'); })
        .catch(() => { hacer.disabled = false; caja.querySelector('.guia-msg').textContent = 'No se pudo; intenta de nuevo.'; });
    };
    caja.querySelectorAll('.guia-op').forEach(b => b.onclick = () => {
      const comentario = caja.querySelector('textarea').value;
      fetch('/guia/opinion', { method: 'POST', credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': token },
        body: JSON.stringify({ pantalla: p.pantalla, opinion: b.dataset.op, comentario }) })
        .then(r => { if (!r.ok) throw new Error(); caja.querySelectorAll('.guia-op').forEach(x => x.classList.remove('elegida'));
          b.classList.add('elegida'); caja.querySelector('.guia-gracias').hidden = false; })
        .catch(() => alert('No se pudo guardar la opinión.'));
    });
  }

  function colocar(caja, objetivo) {
    const w = Math.min(390, window.innerWidth - 24);
    caja.style.width = w + 'px';
    if (!objetivo) { caja.style.left = (window.innerWidth - w) / 2 + 'px'; caja.style.top = '90px'; return; }
    const r = objetivo.getBoundingClientRect();
    const alto = caja.offsetHeight;
    let top = r.bottom + 12;
    if (top + alto > window.innerHeight - 12) top = Math.max(12, r.top - alto - 12);
    if (top < 12 || top + alto > window.innerHeight) top = Math.max(12, window.innerHeight - alto - 12);
    let left = Math.min(Math.max(12, r.left), window.innerWidth - w - 12);
    caja.style.top = top + 'px'; caja.style.left = left + 'px';
  }
})();
