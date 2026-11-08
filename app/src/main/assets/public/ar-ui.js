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
    var unified = document.getElementById('ar-head');
    var hr = (unified || header).getBoundingClientRect();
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

  // Tombol mata diletakkan di atas panel soal bawah (tidak menutupi tombol
  // di pojok panel pada layar kecil), tetapi tidak naik melewati header.
  function placeToggle() {
    var btn = document.getElementById('ar-ui-toggle');
    if (!btn) return;
    var H = window.innerHeight, top = H * 0.46;
    var hd = document.getElementById('ar-head');
    var minTop = hd ? hd.getBoundingClientRect().bottom + 8 : 8;
    if (!document.documentElement.classList.contains('ar-hide-ui')) {
      var ps = document.querySelectorAll('.ar-panel');
      for (var i = 0; i < ps.length; i++) {
        var r = ps[i].getBoundingClientRect();
        if (r.height > 0 && r.bottom > H * 0.6 && r.top > H * 0.25) top = Math.min(top, r.top - 52);
      }
    }
    top = Math.max(minTop, top);
    var v = Math.round(top) + 'px';
    if (btn.style.top !== v) btn.style.top = v;
  }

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


  // 4. Pop-up seragam: semua modal/overlay & kartu hasil di kelima modul diberi
  //    kelas .ar-pop (kartu), .ar-pop-ov (latar), serta tombol diberi varian
  //    seragam (utama / sekunder / tutup). Tampilan diatur ar-theme.css.
  var OVERLAY_SEL = [
    '[class*="inset-0"][class*="bg-black/"]',
    '[class*="inset-0"][class*="bg-slate-900/60"]',
    '[class*="inset-0"][class*="bg-red-900/40"]',
    '[class*="inset-0"][class*="bg-[#2F2F2F]/90"]'
  ].join(',');
  var CARD_SEL = [
    '[class*="bg-card"][class*="max-w-[320px]"]',          // Translasi: kartu hasil/gagal
    '[class*="rounded-2xl"][class*="border-2"][class*="bg-emerald-50/95"]', // Koordinat: hasil benar
    '[class*="rounded-2xl"][class*="border-2"][class*="bg-rose-50/95"]'     // Koordinat: hasil salah
  ].join(',');

  function toneOf(el) {
    var c = (el.className && el.className.baseVal !== undefined) ? el.className.baseVal : (el.className || '');
    var txt = (el.textContent || '').slice(0, 160).toLowerCase();
    if (/rose|red-|border-red|bg-red/.test(c) || /salah|gagal|mati|meleset|belum tepat|hancur/.test(txt)) return 'danger';
    if (/emerald|green|leaf/.test(c) || /berhasil|benar|hebat|selamat|tepat!|selesai/.test(txt)) return 'success';
    return 'info';
  }

  function luminance(color) {
    var m = /rgba?\(([^)]+)\)/.exec(color || '');
    if (!m) return 1;
    var v = m[1].split(',').map(function (x) { return parseFloat(x); });
    if (v.length > 3 && v[3] < 0.15) return 1; // transparan dianggap terang
    return (0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2]) / 255;
  }

  function saturation(color) {
    var m = /rgba?\(([^)]+)\)/.exec(color || '');
    if (!m) return 0;
    var v = m[1].split(',').slice(0, 3).map(function (x) { return parseFloat(x) / 255; });
    var mx = Math.max(v[0], v[1], v[2]), mn = Math.min(v[0], v[1], v[2]);
    return mx === 0 ? 0 : (mx - mn) / mx;
  }

  function classifyButtons(card, panelMode) {
    var buttons = card.querySelectorAll('button');
    var groups = [];
    var cardW = card.getBoundingClientRect().width || 1;
    for (var i = 0; i < buttons.length; i++) {
      var b = buttons[i];
      if (b.id === 'ar-ui-toggle') continue;
      var text = (b.textContent || '').replace(/\s+/g, ' ').trim();
      var r = b.getBoundingClientRect();
      var small = r.width > 0 && r.width < 48 && r.height < 48;
      // Tombol angka keypad / stepper kecil tidak diubah
      if (/^[-+0-9.,⌫]$/.test(text) || (text.length <= 2 && small)) {
        if (!text || /^[×✕x]$/i.test(text)) b.setAttribute('data-ar-btn', 'close');
        continue;
      }
      if (!text) { if (!panelMode) b.setAttribute('data-ar-btn', 'close'); continue; }
      if (/sembunyikan|kecilkan|lihat lengkap/i.test(text)) continue;
      // Di panel: hanya tombol aksi utama yang lebar (mis. Cek Jawaban, Geser!);
      // tombol kapsul melayang (absolute) dibiarkan apa adanya.
      if (panelMode && (r.width < cardW * 0.45 || (r.height < 34 && !/\bw-full\b/.test(b.className)) || getComputedStyle(b).position === 'absolute' || b.closest('.grid'))) continue;
      var bg = getComputedStyle(b).backgroundColor;
      // Sekunder hanya bila latar terang & netral (putih/abu); tombol berwarna = utama
      var bgImg = getComputedStyle(b).backgroundImage;
      var light = (!bgImg || bgImg === 'none') && luminance(bg) > 0.8 && saturation(bg) < 0.25;
      if (!b.getAttribute('data-ar-btn')) b.setAttribute('data-ar-btn', light ? 'secondary' : 'primary');
      if (groups.indexOf(b.parentElement) < 0) groups.push(b.parentElement);
    }
    // Di panel: tombol lain sebaris dengan tombol aksi utama ikut diseragamkan
    if (panelMode) {
      var ctas = card.querySelectorAll('button[data-ar-btn="primary"], button[data-ar-btn="secondary"]');
      for (var c2 = 0; c2 < ctas.length; c2++) {
        var sibs = ctas[c2].parentElement ? ctas[c2].parentElement.children : [];
        for (var s2 = 0; s2 < sibs.length; s2++) {
          var sb = sibs[s2];
          if (sb.tagName === 'BUTTON' && !sb.getAttribute('data-ar-btn') && !sb.closest('.grid') && (sb.textContent || '').trim().length > 2) {
            sb.setAttribute('data-ar-btn', 'secondary');
            sb.setAttribute('data-ar-compact', '1');
          }
        }
      }
    }
    // Pop-up dengan satu tombol aksi: selalu tombol utama
    if (!panelMode) {
      var acts = card.querySelectorAll('button[data-ar-btn="primary"], button[data-ar-btn="secondary"]');
      if (acts.length === 1) acts[0].setAttribute('data-ar-btn', 'primary');
    }
    // Baris tombol: susun rapi berdampingan dengan jarak sama
    for (var g = 0; g < groups.length; g++) {
      var parent = groups[g];
      if (!parent || parent === card) continue;
      var actionable = parent.querySelectorAll(':scope > button[data-ar-btn="primary"], :scope > button[data-ar-btn="secondary"]');
      if (actionable.length >= 2) parent.classList.add('ar-pop-actions');
    }
  }

  function markCard(card, overlay) {
    if (!card || card.nodeType !== 1) return;
    if (!card.classList.contains('ar-pop')) {
      card.classList.add('ar-pop');
      card.setAttribute('data-ar-tone', toneOf(card));
    }
    if (overlay && !overlay.classList.contains('ar-pop-ov')) overlay.classList.add('ar-pop-ov');
    classifyButtons(card);
  }

  function biggestChild(el) {
    var best = null, area = 0;
    for (var i = 0; i < el.children.length; i++) {
      var c = el.children[i];
      var r = c.getBoundingClientRect();
      if (r.width * r.height > area) { area = r.width * r.height; best = c; }
    }
    return best;
  }


  // Panel utama tiap modul (panel soal/penjelasan) diseragamkan dengan gaya
  // panel modul Translasi: kartu putih, sudut membulat, garis atas kuning.
  var PANEL_SEL = [
    '[class*="bg-white/95"][class*="border-t-[4px]"]',                       // Translasi (acuan)
    '.absolute[class*="bottom-3"][class*="bg-white/92"][class*="rounded-3xl"]', // Koordinat
    '[class*="bg-slate-900/85"][class*="rounded-2xl"][class*="flex-col"]',     // Refleksi: panel misi
    '[class*="top-[116px]"] > [class*="bg-slate-900/90"]',                     // Refleksi: kartu cermin
    '[class*="bg-slate-900/95"][class*="rounded-2xl"][class*="shadow-2xl"]',   // Refleksi: penjelasan
    '[class*="bg-white/95"][class*="border-2"][class*="rounded-2xl"][class*="shadow-xl"]', // Rotasi: kartu misi
    '[class*="bg-white/95"][class*="border-2"][class*="rounded-2xl"][class*="shadow-2xl"]', // Rotasi: kartu hasil
    '.absolute.top-14[class*="bg-[#0a120e]"]',                                 // Dilatasi: panel rumus
    '.side-panel',                                                             // Dilatasi: panel samping
    '.bottom-panel',                                                           // Dilatasi: bilah bawah
    '.fixed.bottom-2.left-2.right-2 > div'                                     // Dilatasi: panel kuis
  ].join(',');
  var PILL_SEL = '[class*="bg-black/60"][class*="rounded-[100px]"]';           // Rotasi: bilah tombol sudut

  // Panel soal di bawah layar: lebar & posisi sama di semua modul
  function standardizeBottom(el) {
    if (el.__arStd) return;
    var W = window.innerWidth, H = window.innerHeight;
    var r = el.getBoundingClientRect();
    if (!r.height || r.bottom < H * 0.85 || r.width < W * 0.6) return;
    var cs = getComputedStyle(el);
    if (cs.position === 'absolute' || cs.position === 'fixed') {
      el.classList.add('ar-wrap-bottom');
    } else {
      var parent = el.parentElement;
      var pr = parent ? parent.getBoundingClientRect() : null;
      var pcs = parent ? getComputedStyle(parent) : null;
      if (parent && (pcs.position === 'absolute' || pcs.position === 'fixed') && pr.width < W - 4) {
        parent.classList.add('ar-wrap-bottom');
      } else {
        el.classList.add('ar-panel-std');
      }
    }
    el.__arStd = true;
  }

  function scanPanels() {
    var panels = document.querySelectorAll(PANEL_SEL);
    for (var i = 0; i < panels.length; i++) {
      var el = panels[i];
      if (el.classList.contains('ar-pop')) continue;
      if (!el.classList.contains('ar-panel')) el.classList.add('ar-panel');
      classifyButtons(el, true);
      standardizeBottom(el);
    }
    var pills = document.querySelectorAll(PILL_SEL);
    for (var j = 0; j < pills.length; j++) pills[j].classList.add('ar-pill');
  }

  function scanPopups() {
    var overlays = document.querySelectorAll(OVERLAY_SEL);
    for (var i = 0; i < overlays.length; i++) {
      var ov = overlays[i];
      if (ov.querySelector('canvas')) continue;
      var card = biggestChild(ov);
      // Lewati pembungkus tanpa latar (cari kartu sebenarnya 1–2 tingkat di dalam)
      for (var d = 0; d < 2 && card && card.children.length === 1 &&
           luminance(getComputedStyle(card).backgroundColor) === 1 &&
           getComputedStyle(card).backgroundColor.indexOf('rgba(0, 0, 0, 0)') === 0; d++) {
        card = card.children[0];
      }
      if (card) markCard(card, ov);
    }
    var cards = document.querySelectorAll(CARD_SEL);
    for (var j = 0; j < cards.length; j++) markCard(cards[j], null);
  }


  // 5. HEADER SERAGAM (mengikuti gaya modul Translasi): satu bilah biru penuh
  //    berisi logo, judul, subjudul, dan chip status. Baris tombol bawaan modul
  //    (zoom, info, home, kamera, pilihan level, dsb.) disembunyikan karena
  //    sudah ada di bilah aplikasi (Kembali/Kamera/Muat Ulang/Panduan) atau
  //    tidak diperlukan (zoom bisa dengan cubit dua jari). Kontrol yang penting
  //    tetap tersedia sebagai chip kecil yang meneruskan klik ke tombol asli.
  var HEAD = {
    bird: {
      icon: '🦅', title: 'Koordinat AR', sub: 'Sarang Burung Bubu • Koordinat (x, y)',
      after: function () {
        // Tombol langkah ±0,5 tidak diperlukan (penyetelan halus lewat slider)
        var btns = document.querySelectorAll('.ar-panel button');
        for (var i = 0; i < btns.length; i++) {
          var t = (btns[i].textContent || '').trim();
          if (t === '-0.5' || t === '+0.5') btns[i].setAttribute('data-ar-hide', 'collapse');
        }
        // Notifikasi hasil (toast) di atas: kartu seragam
        var toasts = document.querySelectorAll('[class*="w-[92%]"][class*="max-w-[460px]"] > [class*="rounded-3xl"][class*="border-2"]');
        for (var j = 0; j < toasts.length; j++) {
          var tc = toasts[j];
          tc.classList.add('ar-toast');
          var ok = /akurasi|berhasil|tepat/i.test(tc.textContent || '');
          tc.setAttribute('data-ar-tone', ok ? 'success' : 'danger');
        }
      },
      hide: ['header.absolute[class*="left-3"][class*="right-3"]'],
      chips: function () {
        var h = document.querySelector('header.absolute[class*="left-3"]');
        var t = h ? h.textContent : '';
        var mi = /Misi\s*(\d+\s*\/\s*\d+)/.exec(t), sk = /Skor:\s*(-?\d+)/.exec(t);
        return [mi ? '🐦 ' + mi[1].replace(/\s/g, '') : null, sk ? '⭐ ' + sk[1] : null];
      }
    },
    refleksi: {
      icon: '🪞', title: 'Refleksi AR', sub: 'Gerbang Cermin • Refleksi',
      hide: ['.absolute.top-16.z-30'],
      subFn: function () {
        var h1 = document.querySelector('.absolute.top-16.z-30 h1');
        return h1 && h1.textContent.trim() ? h1.textContent.trim() : null;
      },
      chips: function () {
        var h = document.querySelector('.absolute.top-16.z-30');
        var m = h ? /(\d+)\s*\/\s*(\d+)/.exec(h.textContent) : null;
        return [m ? '🪞 ' + m[1] + '/' + m[2] : null];
      }
    },
    rotasi: {
      icon: '🔄', title: 'Rotasi AR', sub: 'Jungle Rescue • Rotasi 90°, 180°, 270°',
      hide: ['header.pointer-events-auto[class*="justify-between"]'],
      collapse: true,
      chips: function () {
        var h = document.querySelector('header.pointer-events-auto[class*="justify-between"]');
        var m = h ? /Level\s*(\d+)/i.exec(h.textContent) : null;
        return [m ? '🏁 Level ' + m[1] : null];
      },
      actions: [{ label: '▶ Demo', match: /^demo$/i }],
      after: function (head) {
        // Kartu misi Rotasi mengalir di bawah header seragam
        var box = document.querySelector('.absolute.inset-0.z-10.pointer-events-none.flex.flex-col');
        if (box) {
          var want = Math.round(head.getBoundingClientRect().bottom + 8) + 'px';
          if (box.style.paddingTop !== want) box.style.setProperty('padding-top', want, 'important');
        }
      }
    },
    dilatasi: {
      icon: '🐘', title: 'Dilatasi AR', sub: 'Gajah Sumatra • Faktor Skala [O, k]',
      hide: ['.absolute.top-3.left-3.right-3.z-30', '.absolute.right-14.top-0', '.hud-corner'],
      chips: function () {
        var m = /SOAL\s*(\d+\s*\/\s*\d+)/i.exec(document.body.textContent || '');
        var k = /Skor:\s*(\d+)/.exec(document.body.textContent || '');
        return [m ? '📝 Soal ' + m[1].replace(/\s/g, '') : null, k ? '⭐ ' + k[1] : null];
      },
      actions: [{ label: 'Eksplorasi', match: /^eksplorasi$/i, toggle: true },
                { label: 'Kuis', match: /^kuis$/i, toggle: true }],
      lift: ['.absolute.top-14[class*="bg-[#0a120e]"]', '.absolute.top-14.right-3', '.side-panel'],
      after: function () {
        // Panel rumus besar menutupi gajah saat awal: kecilkan sekali saja
        // (dapat dibuka lagi lewat tombol "Panduan Rumus").
        if (window.__arDilFormulaCollapsed) return;
        var panel = document.querySelector('.absolute.top-14[class*="bg-[#0a120e]"]');
        if (!panel) return;
        var btns = panel.querySelectorAll('button');
        for (var i = 0; i < btns.length; i++) {
          if (!(btns[i].textContent || '').trim() && btns[i].querySelector('svg')) {
            window.__arDilFormulaCollapsed = true;
            btns[i].click();
            return;
          }
        }
      }
    },
    translasi: {
      icon: '🌍', title: 'Translasi AR', sub: 'Misi Evakuasi Gempa • Translasi T(a, b)',
      hide: ['#ar-overlay > div.bg-leaf', '[class*="h-[60px]"][class*="bg-leaf"]'],
      collapse: true,
      chips: function () {
        var h = document.querySelector('[class*="h-[60px]"][class*="bg-leaf"]');
        if (!h) return [];
        var t = h.textContent || '';
        var m = /(\d+\s*\/\s*\d+)/.exec(t);
        var hearts = (t.match(/❤️|♥/g) || []).length;
        var chips = [m ? '🐣 ' + m[1].replace(/\s/g, '') : null];
        var lives = h.querySelectorAll('[class*="text-red"], .material-icons').length;
        if (hearts) chips.push('❤️ ' + hearts);
        return chips;
      }
    }
  };

  function findButton(re, scopeSel) {
    var scope = scopeSel ? document.querySelectorAll(scopeSel) : [document];
    for (var s = 0; s < scope.length; s++) {
      var list = scope[s].querySelectorAll('button');
      for (var i = 0; i < list.length; i++) {
        if (list[i].closest('#ar-head')) continue;
        if (re.test((list[i].textContent || '').trim())) return list[i];
      }
    }
    return null;
  }

  function isActiveButton(b) {
    if (!b) return false;
    var bg = getComputedStyle(b).backgroundColor;
    var m = /rgba?\(([^)]+)\)/.exec(bg);
    if (!m) return false;
    var v = m[1].split(',').map(parseFloat);
    return !(v.length > 3 && v[3] < 0.2);
  }

  var IS_MARKER = /[?&]marker=1/.test(location.search);
  function hasAppControls() {
    try { return !!(window.AndroidBridge && window.AndroidBridge.hasAppControls && window.AndroidBridge.hasAppControls()); }
    catch (e) { return false; }
  }

  var ICON_BACK = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M15 18l-6-6 6-6"/></svg>';
  var ICON_HELP = '<svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><path d="M9.5 9.2a2.6 2.6 0 0 1 5 .9c0 1.7-2.5 2.2-2.5 3.6"/><circle cx="12" cy="17" r=".6" fill="currentColor"/></svg>';
  var ICON_CAM = '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><path d="M4 8h3l2-3h6l2 3h3v11H4z"/><circle cx="12" cy="13" r="3.5"/></svg>';

  function cameraActive() { return !!window.__arCameraActive; }

  function toggleAR() {
    try {
      // Di aplikasi: saat AR belum aktif tampilkan pilihan (AR Kamera / Pindai QR di Buku)
      if (hasAppControls() && !cameraActive() && window.AndroidBridge.chooseARMode) { window.AndroidBridge.chooseARMode(); return; }
      if (hasAppControls() && window.AndroidBridge.toggleCamera) { window.AndroidBridge.toggleCamera(); return; }
      if (window.__toggleARCamera) window.__toggleARCamera();
    } catch (e) {}
  }

  function buildHeader(cfg) {
    var head = document.createElement('div');
    head.id = 'ar-head';
    head.innerHTML =
      '<div class="ar-head-main">' +
        '<button type="button" class="ar-head-icon ar-head-back" aria-label="Kembali ke Beranda">' + ICON_BACK + '</button>' +
        '<div class="ar-head-logo"></div>' +
        '<div class="ar-head-text"><div class="ar-head-title"></div><div class="ar-head-sub"></div></div>' +
        '<button type="button" class="ar-head-ar" aria-label="Mode AR kamera">' + ICON_CAM + '<span>Mode AR</span></button>' +
        '<button type="button" class="ar-head-icon ar-head-help" aria-label="Panduan">' + ICON_HELP + '</button>' +
      '</div>' +
      '<div class="ar-head-bar"><div class="ar-head-chips"></div><div class="ar-head-actions"></div></div>';
    head.querySelector('.ar-head-logo').textContent = cfg.icon;
    head.querySelector('.ar-head-title').textContent = cfg.title;
    head.querySelector('.ar-head-back').addEventListener('click', function (ev) {
      ev.preventDefault();
      try { window.AndroidBridge.navigateHome(); } catch (e) {}
    });
    head.querySelector('.ar-head-help').addEventListener('click', function (ev) {
      ev.preventDefault();
      try { window.AndroidBridge.openHelp(); } catch (e) {}
    });
    head.querySelector('.ar-head-ar').addEventListener('click', function (ev) {
      ev.preventDefault();
      toggleAR();
      setTimeout(renderHeader, 250);
    });
    (cfg.actions || []).forEach(function (a) {
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'ar-head-action';
      btn.textContent = a.label;
      btn.addEventListener('click', function (ev) {
        ev.preventDefault();
        ev.stopPropagation();
        var target = findButton(a.match, cfg.hide.join(',')) || findButton(a.match);
        if (target) target.click();
        setTimeout(renderHeader, 150);
      });
      a._el = btn;
      head.querySelector('.ar-head-actions').appendChild(btn);
    });
    window.addEventListener('ar-camera-state', function () { setTimeout(renderHeader, 50); });
    document.body.appendChild(head);
    return head;
  }

  // Pindahkan panel modul yang tadinya diberi jarak untuk bilah aplikasi lama
  // agar menempel rapi tepat di bawah header seragam.
  function liftUnder(el, gap) {
    var head = document.getElementById('ar-head');
    if (!el || !head) return;
    var hb = head.getBoundingClientRect().bottom + (gap || 8);
    var r = el.getBoundingClientRect();
    if (!r.height) return;
    var delta = r.top - hb;
    if (Math.abs(delta) < 3) return;
    var cs = getComputedStyle(el);
    if (cs.position === 'absolute' || cs.position === 'fixed') {
      var cur = parseFloat(cs.top) || 0;
      el.style.setProperty('top', (cur - delta) + 'px', 'important');
    }
  }

  function renderHeader() {
    var cfg = HEAD[mod];
    if (!cfg || !document.body) return;
    var root = document.documentElement;
    root.setAttribute('data-ar-head', IS_MARKER ? 'marker' : '1');
    var head = document.getElementById('ar-head') || buildHeader(cfg);
    var app = hasAppControls();
    head.classList.toggle('no-app', !app);
    head.classList.toggle('is-marker', IS_MARKER);

    cfg.hide.forEach(function (sel) {
      var els = document.querySelectorAll(sel);
      for (var i = 0; i < els.length; i++) els[i].setAttribute('data-ar-hide', cfg.collapse ? 'collapse' : '1');
    });
    var sub = (cfg.subFn && cfg.subFn()) || cfg.sub;
    var subEl = head.querySelector('.ar-head-sub');
    if (subEl.textContent !== sub) subEl.textContent = sub;

    var chips = (cfg.chips() || []).filter(Boolean);
    var chipsEl = head.querySelector('.ar-head-chips');
    var html = chips.map(function (c) { return '<span class="ar-head-chip">' + c.replace(/</g, '&lt;') + '</span>'; }).join('');
    if (chipsEl.innerHTML !== html) chipsEl.innerHTML = html;
    (cfg.actions || []).forEach(function (a) {
      if (!a.toggle || !a._el) return;
      a._el.classList.toggle('is-active', isActiveButton(findButton(a.match, cfg.hide.join(','))));
    });
    var bar = head.querySelector('.ar-head-bar');
    bar.style.display = (chips.length || (cfg.actions || []).length) ? '' : 'none';

    var arBtn = head.querySelector('.ar-head-ar');
    var on = cameraActive();
    arBtn.classList.toggle('is-active', on);
    var label = arBtn.querySelector('span');
    var want = on ? 'AR Aktif' : 'Mode AR';
    if (label.textContent !== want) label.textContent = want;

    (cfg.lift || []).forEach(function (sel) {
      var els = document.querySelectorAll(sel);
      for (var i = 0; i < els.length; i++) liftUnder(els[i], 8);
    });
    if (cfg.after) cfg.after(head);
  }

  // Tombol bawaan modul yang menduplikasi bilah aplikasi Android (kamera AR
  // & kembali ke beranda) disembunyikan saat berjalan di dalam aplikasi.
  var DUP_TEXT = /^(📸\s*)?(mode ar|ar aktif|mulai ar|mulai mode ar \(kamera\)|📷\s*mulai mode ar \(kamera\))$/i;
  function hideDuplicates() {
    // Tombol "Pindahkan Meja" (Translasi) tidak diperlukan: posisi diatur dari Mode AR
    var all = document.querySelectorAll('button');
    for (var j = 0; j < all.length; j++) {
      if (/Pindahkan Meja/i.test(all[j].textContent || '')) all[j].setAttribute('data-ar-hide', 'collapse');
    }
    // Dilatasi: pita "Preview Virtual 3D • Seret untuk memutar kamera" menumpuk
    // dengan tombol Panduan Rumus di bawah header -> disembunyikan
    var pills = document.querySelectorAll('.absolute[class*="bg-black/80"]');
    for (var q = 0; q < pills.length; q++) {
      if (/Preview Virtual 3D/i.test(pills[q].textContent || '')) pills[q].setAttribute('data-ar-hide', 'collapse');
    }
    if (!window.AndroidBridge) return;
    document.documentElement.setAttribute('data-ar-host', 'android');
    var list = document.querySelectorAll('button');
    for (var i = 0; i < list.length; i++) {
      var b = list[i];
      if (b.closest('#ar-head') || b.closest('.ar-pop')) continue;
      var t = (b.textContent || '').replace(/\s+/g, ' ').trim();
      if (DUP_TEXT.test(t) || /^📷\s*Mulai Mode AR/i.test(t)) b.setAttribute('data-ar-hide', '1');
    }
  }

  var scheduled = false;
  function schedule() {
    if (scheduled) return;
    scheduled = true;
    requestAnimationFrame(function () {
      scheduled = false;
      try { if (mod === 'refleksi') fixRefleksiStack(); } catch (e) {}
      try { scanPanels(); } catch (e) {}
      try { scanPopups(); } catch (e) {}
      try { renderHeader(); } catch (e) {}
      try {
        // tinggi header seragam -> dipakai CSS agar pop-up tidak tertutup header
        var hd = document.getElementById('ar-head');
        if (hd) document.documentElement.style.setProperty('--ar-head-h', Math.round(hd.getBoundingClientRect().bottom) + 'px');
      } catch (e) {}
      try { placeToggle(); } catch (e) {}
      try { hideDuplicates(); } catch (e) {}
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
