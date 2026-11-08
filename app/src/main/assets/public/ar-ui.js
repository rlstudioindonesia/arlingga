/*
 * Transformath — Perbaikan tata letak runtime untuk modul AR.
 * Dimuat (defer) oleh setiap index.html modul bersama ar-theme.css.
 * Hanya menyentuh tata letak; logika game/AR modul tidak diubah.
 */
(function () {
  if (window.__arUiInstalled) return;
  window.__arUiInstalled = true;

  var path = (location.pathname || '').toLowerCase();
  var mod = /\/(bird|refleksi|translasi|rotasi|dilatasi)\//.exec(path);
  mod = mod ? mod[1] : '';
  try { document.documentElement.setAttribute('data-ar-module', mod); } catch (e) {}

  // 1. Gambar (logo) yang gagal dimuat disembunyikan, bukan tampil ikon rusak
  document.addEventListener('error', function (ev) {
    var t = ev.target;
    if (t && t.tagName === 'IMG') t.setAttribute('data-ar-broken', '1');
  }, true);

  // 2. Refleksi: header atas memakai flex-wrap sehingga di layar sempit
  //    menjadi 2–3 baris dan menimpa kartu "Cermin" (top:116px tetap).
  //    Posisikan kartu tepat di bawah header, berapa pun tingginya.
  function fixRefleksiStack() {
    var header = document.querySelector('.absolute.top-16.z-30');
    var card = document.querySelector('.absolute.z-20[class*="top-[116px]"]');
    if (!header || !card) return;
    var parent = card.offsetParent || document.body;
    var pr = parent.getBoundingClientRect();
    var hr = header.getBoundingClientRect();
    var top = Math.round(hr.bottom - pr.top + 8);
    if (card.style.top !== top + 'px') card.style.top = top + 'px';
  }


  // 3. Tombol "Sembunyikan Menu": menyembunyikan semua panel/menu modul agar
  //    objek 3D AR terlihat penuh (panel sering menutupi aset AR). Ketuk lagi
  //    untuk menampilkan menu. Hanya <canvas> 3D yang tetap terlihat.
  var EYE = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/></svg>';
  var EYE_OFF = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M17.9 17.9A10.4 10.4 0 0 1 12 19c-6.4 0-10-7-10-7a18.6 18.6 0 0 1 5.1-5.9M9.9 5.2A9.6 9.6 0 0 1 12 5c6.4 0 10 7 10 7a18.7 18.7 0 0 1-2.2 3.2M14.1 14.1a3 3 0 1 1-4.2-4.2"/><path d="M2 2l20 20"/></svg>';

  function setUiHidden(hidden) {
    var root = document.documentElement;
    if (hidden) root.classList.add('ar-hide-ui'); else root.classList.remove('ar-hide-ui');
    var btn = document.getElementById('ar-ui-toggle');
    if (btn) {
      btn.innerHTML = hidden ? EYE_OFF : EYE;
      btn.setAttribute('aria-pressed', hidden ? 'true' : 'false');
      btn.setAttribute('aria-label', hidden ? 'Tampilkan menu' : 'Sembunyikan menu agar objek AR terlihat');
      btn.title = hidden ? 'Tampilkan menu' : 'Sembunyikan menu';
    }
  }
  window.__arSetUiHidden = setUiHidden;

  function installToggle() {
    if (document.getElementById('ar-ui-toggle') || !document.body) return;
    var btn = document.createElement('button');
    btn.id = 'ar-ui-toggle';
    btn.type = 'button';
    btn.className = 'ar-ui-keep';
    btn.addEventListener('click', function (ev) {
      ev.preventDefault();
      ev.stopPropagation();
      setUiHidden(!document.documentElement.classList.contains('ar-hide-ui'));
    });
    document.body.appendChild(btn);
    setUiHidden(false);
  }

  var scheduled = false;
  function schedule() {
    if (scheduled) return;
    scheduled = true;
    requestAnimationFrame(function () {
      scheduled = false;
      try { if (mod === 'refleksi') fixRefleksiStack(); } catch (e) {}
    });
  }

  function start() {
    installToggle();
    schedule();
    try {
      new MutationObserver(schedule).observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['class'] });
    } catch (e) {}
    window.addEventListener('resize', schedule);
    setInterval(schedule, 1000);
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})();
