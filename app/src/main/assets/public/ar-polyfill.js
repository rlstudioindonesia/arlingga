(function() {
  if (window.__arPolyfillInstalled) return;
  window.__arPolyfillInstalled = true;
  window.__arCameraInstalled = true;
  window.__arCameraActive = Boolean(window.location && window.location.search && window.location.search.indexOf('marker=1') !== -1);
  window.__arStream = null;
  window.__activeXRSession = null;

  // --- 0. Resolusi render: devicePixelRatio dibatasi 1,75 ---
  // (dulu 1,0: di layar HP 2,5-3x tampilan 3D jadi pecah/buram dan harus
  // di-zoom). 1,75 tajam namun hemat GPU; bila HP tidak kuat, kualitas
  // adaptif (bagian 0a) menurunkannya bertahap sampai 1,0.
  var DPR_MAX = 1.75;
  try {
    var realDpr = window.devicePixelRatio || 1;
    var safeDpr = Math.min(realDpr, DPR_MAX);
    Object.defineProperty(window, 'devicePixelRatio', {
      get: function() { return safeDpr; },
      configurable: true
    });
  } catch (e) {}

  // --- 0a. Kualitas adaptif agar tidak lag ---
  // FPS diukur dari requestAnimationFrame. Tiap kali < 24 fps selama 3 detik,
  // turun satu tingkat: resolusi render -0,25 (mis. 1,75 -> 1,5 -> 1,25 ->
  // 1,0), lalu bayangan diperbarui tiap 6 frame. Tidak pernah di bawah 1,0
  // agar tampilan tidak pecah. Diterapkan lewat __arRenderHook.
  var PERF = { fps: 60, slow: 0, level: 0, ratio: 0, shadowLite: false, r: null, n: 0, last: 0, acc: 0, cnt: 0 };
  window.__arPerf = function() { return { fps: Math.round(PERF.fps), level: PERF.level, ratio: PERF.r ? PERF.r.getPixelRatio() : null }; };
  (function perfLoop(t) {
    try {
      if (PERF.last && t - PERF.last < 250 && !document.hidden) { PERF.acc += t - PERF.last; PERF.cnt++; }
      PERF.last = t;
      if (PERF.acc >= 1000) {
        PERF.fps = PERF.cnt * 1000 / PERF.acc; PERF.acc = 0; PERF.cnt = 0;
        PERF.slow = PERF.fps < 24 ? PERF.slow + 1 : 0;
        if (PERF.slow >= 3 && PERF.r) {
          PERF.slow = 0;
          var cur = PERF.r.getPixelRatio();
          if (cur > 1.01) { PERF.ratio = Math.max(1, Math.round((cur - 0.25) * 4) / 4); safeDpr = PERF.ratio; PERF.level++; }
          else if (!PERF.shadowLite) { PERF.shadowLite = true; PERF.level++; }
        }
      }
    } catch (e) {}
    requestAnimationFrame(perfLoop);
  })(0);
  function perfHook(renderer) {
    if (!renderer || !renderer.shadowMap) return;
    PERF.r = renderer;
    if (PERF.shadowLite && renderer.shadowMap.enabled) {
      renderer.shadowMap.autoUpdate = false;
      if (PERF.n++ % 6 === 0) renderer.shadowMap.needsUpdate = true;
    }
    if (PERF.ratio && renderer.getPixelRatio() > PERF.ratio + 0.01) renderer.setPixelRatio(PERF.ratio);
  }

  // --- 0b. ServiceWorker & PWA Disabler: Completely disable ServiceWorker and PWA install prompts ---
  try {
    window.addEventListener('beforeinstallprompt', function(e) {
      e.preventDefault();
      e.stopImmediatePropagation();
    }, true);
    if (typeof navigator !== 'undefined' && 'serviceWorker' in navigator) {
      navigator.serviceWorker.register = function() {
        return Promise.resolve({ scope: '/', unregister: function() { return Promise.resolve(true); } });
      };
      if (navigator.serviceWorker.getRegistrations) {
        navigator.serviceWorker.getRegistrations().then(function(regs) {
          regs.forEach(function(r) { r.unregister(); });
        });
      }
    }
  } catch (e) {}

  // --- 1. WebGL Context creation & Context Loss Guard ---
  try {
    if (typeof HTMLCanvasElement !== 'undefined') {
      var origGetContext = HTMLCanvasElement.prototype.getContext;
      HTMLCanvasElement.prototype.getContext = function(type, attribs) {
        if (type === 'webgl' || type === 'webgl2' || type === 'experimental-webgl') {
          var opts = Object.assign({
            alpha: true,
            antialias: false,
            failIfMajorPerformanceCaveat: false,
            powerPreference: 'low-power',
            preserveDrawingBuffer: false
          }, attribs || {});

          var gl = origGetContext.call(this, type, opts);
          if (!gl && type === 'webgl2') {
            gl = origGetContext.call(this, 'webgl', opts);
          }
          if (gl) {
            this.addEventListener('webglcontextlost', function(e) {
              e.preventDefault();
              console.warn('WebGL context lost handled gracefully');
            }, false);
          }
          return gl;
        }
        return origGetContext.apply(this, arguments);
      };
    }
  } catch (e) {}

  // --- 1b. WebGL Transparent ClearColor & Zero-Count Draw Call Guard ---
  function wrapGLClearColor(proto) {
    if (!proto || !proto.clearColor || proto.__arClearWrapped) return;
    proto.__arClearWrapped = true;
    var origClearColor = proto.clearColor;
    proto.clearColor = function(r, g, b, a) {
      if (window.__arCameraActive) {
        return origClearColor.call(this, 0, 0, 0, 0);
      }
      return origClearColor.call(this, r, g, b, a);
    };
    if (proto.drawArrays) {
      var origDrawArrays = proto.drawArrays;
      proto.drawArrays = function(mode, first, count) {
        if (!count || count <= 0) return;
        return origDrawArrays.call(this, mode, first, count);
      };
    }
    if (proto.drawElements) {
      var origDrawElements = proto.drawElements;
      proto.drawElements = function(mode, count, type, offset) {
        if (!count || count <= 0) return;
        return origDrawElements.call(this, mode, count, type, offset);
      };
    }
    if (proto.drawArraysInstanced) {
      var origDrawArraysInstanced = proto.drawArraysInstanced;
      proto.drawArraysInstanced = function(mode, first, count, primcount) {
        if (!count || count <= 0 || !primcount || primcount <= 0) return;
        return origDrawArraysInstanced.call(this, mode, first, count, primcount);
      };
    }
    if (proto.drawElementsInstanced) {
      var origDrawElementsInstanced = proto.drawElementsInstanced;
      proto.drawElementsInstanced = function(mode, count, type, offset, primcount) {
        if (!count || count <= 0 || !primcount || primcount <= 0) return;
        return origDrawElementsInstanced.call(this, mode, count, type, offset, primcount);
      };
    }
    if (proto.getExtension) {
      var origGetExtension = proto.getExtension;
      proto.getExtension = function(name) {
        var ext = origGetExtension.call(this, name);
        if (ext && name === 'ANGLE_instanced_arrays' && !ext.__arInstancedWrapped) {
          ext.__arInstancedWrapped = true;
          if (ext.drawArraysInstancedANGLE) {
            var origDAIA = ext.drawArraysInstancedANGLE;
            ext.drawArraysInstancedANGLE = function(mode, first, count, primcount) {
              if (!count || count <= 0 || !primcount || primcount <= 0) return;
              return origDAIA.call(this, mode, first, count, primcount);
            };
          }
          if (ext.drawElementsInstancedANGLE) {
            var origDEIA = ext.drawElementsInstancedANGLE;
            ext.drawElementsInstancedANGLE = function(mode, count, type, offset, primcount) {
              if (!count || count <= 0 || !primcount || primcount <= 0) return;
              return origDEIA.call(this, mode, count, type, offset, primcount);
            };
          }
        }
        return ext;
      };
    }
    if (!proto.makeXRCompatible) {
      proto.makeXRCompatible = function() {
        return Promise.resolve();
      };
    } else {
      var origMakeXR = proto.makeXRCompatible;
      proto.makeXRCompatible = function() {
        try {
          return origMakeXR.call(this).catch(function() {});
        } catch (e) {
          return Promise.resolve();
        }
      };
    }
  }
  if (typeof WebGLRenderingContext !== 'undefined') wrapGLClearColor(WebGLRenderingContext.prototype);
  if (typeof WebGL2RenderingContext !== 'undefined') wrapGLClearColor(WebGL2RenderingContext.prototype);

  // --- 2. CSS Transparency Management ---
  function setPageTransparent(transparent) {
    try { document.documentElement.setAttribute('data-ar-cam', transparent ? '1' : '0'); } catch (e0) {}
    try {
      var styleEl = document.getElementById('ar-transparency-style');
      if (transparent) {
        if (!styleEl) {
          styleEl = document.createElement('style');
          styleEl.id = 'ar-transparency-style';
          styleEl.textContent = [
            'html, body, #root, #app, app-root, #ar-overlay, .bg-jungle, div.w-screen.h-screen {',
            '  background: transparent !important;',
            '  background-color: transparent !important;',
            '  background-image: none !important;',
            '}',
            'canvas {',
            '  background: transparent !important;',
            '  touch-action: none !important;',
            '}',
            'video {',
            '  opacity: 0 !important;',
            '}'
          ].join('\n');
          (document.head || document.documentElement).appendChild(styleEl);
        }
      } else {
        if (styleEl) styleEl.remove();
      }
    } catch (e) {}
  }
  if (window.__arCameraActive) {
    setPageTransparent(true);
  }

  // --- 3. Floating Exit AR Pill (handled natively by module headers & TopBar) ---
  function updateExitARButton() {
    try {
      var btn = document.getElementById('ar-polyfill-exit-btn');
      if (btn) btn.remove();
    } catch (e) {}
  }

  // --- 3b. Synthetic MediaStream for Android Native Camera Mode ---
  // Returns a lightweight synthetic MediaStream with a 1fps transparent video track without invoking Chromium's cr_VideoCapture
  function createSyntheticARStream() {
    return {
      id: 'synthetic-ar-stream',
      active: true,
      getTracks: function() { return []; },
      getVideoTracks: function() { return []; },
      getAudioTracks: function() { return []; }
    };
  }

  if (navigator.mediaDevices) {
    navigator.mediaDevices.getUserMedia = async function(constraints) {
      setPageTransparent(true);
      window.__arCameraActive = true;
      if (window.AndroidBridge && window.AndroidBridge.onCameraStatus) {
        window.AndroidBridge.onCameraStatus(true);
      }
      var s = createSyntheticARStream();
      window.__arStream = s;
      return s;
    };
  }

  // --- 4. Camera Stream Controller ---
  window.__openARCamera = async function(skipAutoTrigger) {
    try {
      setPageTransparent(true);
      window.__arCameraActive = true;

      if (window.AndroidBridge && window.AndroidBridge.onCameraStatus) {
        window.AndroidBridge.onCameraStatus(true);
      }
      if (!window.__arStream) {
        window.__arStream = createSyntheticARStream();
      }

      updateExitARButton();
      window.dispatchEvent(new CustomEvent('ar-camera-state', { detail: { active: true } }));
      if (!skipAutoTrigger) {
        triggerModuleARIfNeeded();
      }
      return true;
    } catch (err) {
      console.error('Error in __openARCamera:', err);
      return false;
    }
  };

  window.__closeARCamera = function() {
    window.__arCameraActive = false;
    setPageTransparent(false);
    updateExitARButton(false);

    if (window.__activeXRSession) {
      var sess = window.__activeXRSession;
      window.__activeXRSession = null;
      try {
        sess.end();
      } catch (e) {}
    }

    if (window.__arStream) {
      try {
        window.__arStream.getTracks().forEach(function(t) { t.stop(); });
      } catch (e) {}
      window.__arStream = null;
    }

    var video = document.getElementById('ar-native-camera-feed');
    if (video) {
      video.srcObject = null;
      video.style.display = 'none';
    }

    if (window.AndroidBridge && window.AndroidBridge.onCameraStatus) {
      window.AndroidBridge.onCameraStatus(false);
    }
    window.dispatchEvent(new CustomEvent('ar-camera-state', { detail: { active: false } }));
  };

  window.__toggleARCamera = function() {
    if (window.__arCameraActive) {
      window.__closeARCamera();
      return false;
    } else {
      window.__openARCamera(false);
      return true;
    }
  };

  function triggerModuleARIfNeeded() {
    var curPath = (window.location.pathname || '').toLowerCase();
    if (curPath.indexOf('dilatasi') !== -1 || curPath.indexOf('rotasi') !== -1 || curPath.indexOf('refleksi') !== -1 || curPath.indexOf('translasi') !== -1 || curPath.indexOf('bird') !== -1) {
      window.__triggeringModuleAR = false;
      return;
    }
    if (window.__activeXRSession || window.__triggeringModuleAR) return;
    window.__triggeringModuleAR = true;
    var attempts = 0;
    var maxAttempts = 30;

    function tryActivate() {
      attempts++;
      try {
        if (!window.__arCameraActive) {
          window.__triggeringModuleAR = false;
          return;
        }
        if (window.__activeXRSession) {
          window.__triggeringModuleAR = false;
          return;
        }
        // Find module's AR launch button if present
        var selectors = [
          '#ARButton',
          'button[title="Buka Mode AR Kamera"]',
          'button[aria-label="Buka Mode AR Kamera"]'
        ];
        for (var i = 0; i < selectors.length; i++) {
          var el = document.querySelector(selectors[i]);
          if (el && !el.disabled) {
            el.click();
            window.__triggeringModuleAR = false;
            return;
          }
        }
        var buttons = document.querySelectorAll('button');
        for (var j = 0; j < buttons.length; j++) {
          var b = buttons[j];
          if (b.id === 'ar-polyfill-exit-btn') continue;
          var txt = (b.textContent || '').trim().toLowerCase();
          if (
            txt === 'mulai ar' ||
            txt === 'enter ar' ||
            txt === 'start ar' ||
            txt.includes('main ar (hp)') ||
            txt.includes('mode ar (hp)') ||
            txt.includes('mode ar kamera') ||
            txt.includes('buka mode ar') ||
            txt.includes('mulai mode ar') ||
            txt.includes('mode ar (scan lantai)')
          ) {
            b.click();
            window.__triggeringModuleAR = false;
            return;
          }
        }
      } catch (e) {}

      if (attempts < maxAttempts && window.__arCameraActive && !window.__activeXRSession) {
        setTimeout(tryActivate, 140);
      } else {
        window.__triggeringModuleAR = false;
      }
    }

    setTimeout(tryActivate, 100);
  }

  // --- 5. Matrix & Math Helpers for WebXR Pose & Hit-Test ---
  function createIdentityMatrix() {
    return new Float32Array([
      1, 0, 0, 0,
      0, 1, 0, 0,
      0, 0, 1, 0,
      0, 0, 0, 1
    ]);
  }

  function makePerspective(fovYRad, aspect, near, far) {
    var f = 1.0 / Math.tan(fovYRad / 2);
    var nf = 1.0 / (near - far);
    return new Float32Array([
      f / aspect, 0, 0, 0,
      0, f, 0, 0,
      0, 0, (far + near) * nf, -1,
      0, 0, (2 * far * near) * nf, 0
    ]);
  }

  function makeLookAtWorldMatrix(eye, target, up) {
    var zx = eye[0] - target[0];
    var zy = eye[1] - target[1];
    var zz = eye[2] - target[2];
    var zLen = Math.hypot(zx, zy, zz) || 1;
    zx /= zLen; zy /= zLen; zz /= zLen;

    var xx = up[1] * zz - up[2] * zy;
    var xy = up[2] * zx - up[0] * zz;
    var xz = up[0] * zy - up[1] * zx;
    var xLen = Math.hypot(xx, xy, xz) || 1;
    xx /= xLen; xy /= xLen; xz /= xLen;

    var yx = zy * xz - zz * xy;
    var yy = zz * xx - zx * xz;
    var yz = zx * xy - zy * xx;

    return new Float32Array([
      xx, xy, xz, 0,
      yx, yy, yz, 0,
      zx, zy, zz, 0,
      eye[0], eye[1], eye[2], 1
    ]);
  }

  function invertRigidMatrix(m) {
    var r00 = m[0], r01 = m[1], r02 = m[2];
    var r10 = m[4], r11 = m[5], r12 = m[6];
    var r20 = m[8], r21 = m[9], r22 = m[10];
    var tx = m[12], ty = m[13], tz = m[14];

    var itx = -(r00 * tx + r01 * ty + r02 * tz);
    var ity = -(r10 * tx + r11 * ty + r12 * tz);
    var itz = -(r20 * tx + r21 * ty + r22 * tz);

    return new Float32Array([
      r00, r10, r20, 0,
      r01, r11, r21, 0,
      r02, r12, r22, 0,
      itx, ity, itz, 1
    ]);
  }

  function matrixToQuaternion(m) {
    var m00 = m[0], m10 = m[1], m20 = m[2];
    var m01 = m[4], m11 = m[5], m21 = m[6];
    var m02 = m[8], m12 = m[9], m22 = m[10];
    var trace = m00 + m11 + m22;
    var x, y, z, w, s;
    if (trace > 0) {
      s = 0.5 / Math.sqrt(trace + 1.0);
      w = 0.25 / s;
      x = (m21 - m12) * s;
      y = (m02 - m20) * s;
      z = (m10 - m01) * s;
    } else if (m00 > m11 && m00 > m22) {
      s = 2.0 * Math.sqrt(1.0 + m00 - m11 - m22);
      w = (m21 - m12) / s;
      x = 0.25 * s;
      y = (m01 + m10) / s;
      z = (m02 + m20) / s;
    } else if (m11 > m22) {
      s = 2.0 * Math.sqrt(1.0 + m11 - m00 - m22);
      w = (m02 - m20) / s;
      x = (m01 + m10) / s;
      y = 0.25 * s;
      z = (m12 + m21) / s;
    } else {
      s = 2.0 * Math.sqrt(1.0 + m22 - m00 - m11);
      w = (m10 - m01) / s;
      x = (m02 + m20) / s;
      y = (m12 + m21) / s;
      z = 0.25 * s;
    }
    return { x: x, y: y, z: z, w: w };
  }

  // --- 6. WebXR Classes Polyfill ---
  function SimpleEventTarget() {
    this.__listeners = {};
  }
  SimpleEventTarget.prototype.addEventListener = function(type, fn) {
    if (!fn) return;
    if (!this.__listeners[type]) this.__listeners[type] = [];
    if (this.__listeners[type].indexOf(fn) === -1) {
      this.__listeners[type].push(fn);
    }
    if (type === 'inputsourceschange' && !this._ended && this.inputSources && this.inputSources.length > 0) {
      var selfTarget = this;
      setTimeout(function() {
        if (!selfTarget._ended && selfTarget.inputSources && selfTarget.inputSources.length > 0) {
          try {
            var evt = {
              type: 'inputsourceschange',
              target: selfTarget,
              session: selfTarget,
              added: selfTarget.inputSources.slice(),
              removed: []
            };
            if (typeof fn === 'function') {
              fn.call(selfTarget, evt);
            } else if (fn && typeof fn.handleEvent === 'function') {
              fn.handleEvent(evt);
            }
          } catch (e) {}
        }
      }, 15);
    }
  };
  SimpleEventTarget.prototype.removeEventListener = function(type, fn) {
    if (!this.__listeners[type]) return;
    this.__listeners[type] = this.__listeners[type].filter(function(f) { return f !== fn; });
  };
  SimpleEventTarget.prototype.dispatchEvent = function(evt) {
    if (!evt || !evt.type) return true;
    if (!evt.target) evt.target = this;
    var list = (this.__listeners[evt.type] || []).slice();
    for (var i = 0; i < list.length; i++) {
      try {
        if (typeof list[i] === 'function') {
          list[i].call(this, evt);
        } else if (list[i] && typeof list[i].handleEvent === 'function') {
          list[i].handleEvent(evt);
        }
      } catch (e) {
        console.warn('XR event listener error:', e);
      }
    }
    var onProp = this['on' + evt.type];
    if (typeof onProp === 'function') {
      try { onProp.call(this, evt); } catch (e) {}
    }
    return true;
  };

  function XRSpace() {
    SimpleEventTarget.call(this);
  }
  XRSpace.prototype = Object.create(SimpleEventTarget.prototype);
  XRSpace.prototype.constructor = XRSpace;

  function XRRigidTransform(position, orientation) {
    var pos = position || { x: 0, y: 0, z: 0, w: 1 };
    var ori = orientation || { x: 0, y: 0, z: 0, w: 1 };
    this.position = { x: pos.x || 0, y: pos.y || 0, z: pos.z || 0, w: 1 };
    this.orientation = {
      x: ori.x || 0,
      y: ori.y || 0,
      z: ori.z || 0,
      w: ori.w !== undefined ? ori.w : 1
    };
    var x = this.orientation.x, y = this.orientation.y, z = this.orientation.z, w = this.orientation.w;
    var x2 = x + x, y2 = y + y, z2 = z + z;
    var xx = x * x2, xy = x * y2, xz = x * z2;
    var yy = y * y2, yz = y * z2, zz = z * z2;
    var wx = w * x2, wy = w * y2, wz = w * z2;
    this.matrix = new Float32Array([
      1 - (yy + zz), xy + wz, xz - wy, 0,
      xy - wz, 1 - (xx + zz), yz + wx, 0,
      xz + wy, yz - wx, 1 - (xx + yy), 0,
      this.position.x, this.position.y, this.position.z, 1
    ]);
    var invMat = invertRigidMatrix(this.matrix);
    var invQuat = matrixToQuaternion(invMat);
    this.inverse = {
      position: { x: invMat[12], y: invMat[13], z: invMat[14], w: 1 },
      orientation: invQuat,
      matrix: invMat
    };
  }

  XRRigidTransform.fromMatrix = function(mat) {
    var t = new XRRigidTransform();
    t.matrix = new Float32Array(mat);
    t.position = { x: mat[12], y: mat[13], z: mat[14], w: 1 };
    t.orientation = matrixToQuaternion(mat);
    var invMat = invertRigidMatrix(mat);
    t.inverse = {
      position: { x: invMat[12], y: invMat[13], z: invMat[14], w: 1 },
      orientation: matrixToQuaternion(invMat),
      matrix: invMat
    };
    return t;
  };

  function XRReferenceSpace(type, transform) {
    XRSpace.call(this);
    this.type = type || 'local-floor';
    this._transform = transform || new XRRigidTransform();
  }
  XRReferenceSpace.prototype = Object.create(XRSpace.prototype);
  XRReferenceSpace.prototype.constructor = XRReferenceSpace;
  XRReferenceSpace.prototype.getOffsetReferenceSpace = function(offset) {
    return new XRReferenceSpace(this.type, offset);
  };

  function XRRay(origin, direction) {
    this.origin = Object.assign({ x: 0, y: 0, z: 0, w: 1 }, origin || {});
    this.direction = Object.assign({ x: 0, y: 0, z: -1, w: 0 }, direction || {});
    this.matrix = createIdentityMatrix();
  }

  function XRLayer() {}
  function XRWebGLLayer(session, gl, options) {
    XRLayer.call(this);
    this.session = session;
    this.gl = gl;
    this.context = gl;
    var canvas = gl && gl.canvas ? gl.canvas : { width: window.innerWidth, height: window.innerHeight };
    this.framebuffer = null; // Render directly to transparent canvas
    this.framebufferWidth = canvas.width || Math.round(window.innerWidth * (window.devicePixelRatio || 1));
    this.framebufferHeight = canvas.height || Math.round(window.innerHeight * (window.devicePixelRatio || 1));
    this.ignoreDepthValues = false;
    this.fixedFoveation = 0;
    this.antialias = options && options.antialias !== undefined ? options.antialias : true;
  }
  XRWebGLLayer.prototype = Object.create(XRLayer.prototype);
  XRWebGLLayer.prototype.constructor = XRWebGLLayer;
  XRWebGLLayer.prototype.getViewport = function(view) {
    var canvas = this.gl && this.gl.canvas ? this.gl.canvas : null;
    var w = canvas && canvas.width ? canvas.width : this.framebufferWidth;
    var h = canvas && canvas.height ? canvas.height : this.framebufferHeight;
    return { x: 0, y: 0, width: w, height: h };
  };
  XRWebGLLayer.getNativeFramebufferScaleFactor = function() {
    return 1;
  };

  // Expose WebXR classes on window
  window.XRSpace = XRSpace;
  window.XRReferenceSpace = XRReferenceSpace;
  window.XRRigidTransform = XRRigidTransform;
  window.XRRay = XRRay;
  window.XRLayer = XRLayer;
  window.XRWebGLLayer = XRWebGLLayer;
  window.XRWebGLBinding = undefined;
  window.XRMediaBinding = undefined;

  // --- 7. Per-Module Camera & Hit-Test Calibration ---
  function getModuleCalibration() {
    var path = (window.location.pathname || '').toLowerCase();
    if (path.indexOf('translasi') !== -1) {
      // Translasi board is 35cm wide (scale 0.025)
      return { target: [0, -0.22, -0.55], distance: 0.62, pitch: 0.36 };
    }
    if (path.indexOf('refleksi') !== -1) {
      // Refleksi mirror gate is 38cm wide (scale 0.032)
      return { target: [0, -0.18, -0.75], distance: 0.82, pitch: 0.25 };
    }
    if (path.indexOf('rotasi') !== -1) {
      // Rotasi jungle rescue board (scale 0.4)
      return { target: [0, -0.32, -1.2], distance: 1.55, pitch: 0.42 };
    }
    if (path.indexOf('dilatasi') !== -1) {
      // Dilatasi elephant grid (scale 0.06)
      return { target: [0, -0.35, -1.25], distance: 1.45, pitch: 0.35 };
    }
    // Bird coordinate terrain (scale 0.07)
    return { target: [0, -0.35, -1.3], distance: 1.55, pitch: 0.38 };
  }

  // --- 8. Polyfill XRSession ---
  function PolyfillXRSession(mode, options) {
    SimpleEventTarget.call(this);
    var self = this;
    this.mode = mode || 'immersive-ar';
    this.environmentBlendMode = 'alpha-blend';
    this.interactionMode = 'screen-space';
    this.visibilityState = 'visible';
    this.frameRate = 60;
    this.supportedFrameRates = new Float32Array([30, 60]);
    this.enabledFeatures = ['viewer', 'local', 'local-floor', 'bounded-floor', 'hit-test', 'dom-overlay', 'anchors'];
    this.isSystemKeyboardSupported = false;
    this.renderState = {
      baseLayer: null,
      depthNear: 0.02,
      depthFar: 500,
      inlineVerticalFieldOfView: Math.PI / 3,
      layers: []
    };
    if (options && options.domOverlay) {
      this.domOverlayState = { type: 'screen' };
    }

    var cal = getModuleCalibration();
    this._target = cal.target.slice();
    this._targetCenter = cal.target.slice();
    this._distance = cal.distance;
    this._targetDistance = cal.distance;
    this._yaw = 0;
    this._targetYaw = 0;
    this._pitch = cal.pitch;
    this._targetPitch = cal.pitch;
    this._velYaw = 0;
    this._velPitch = 0;
    this._gyroYaw = 0;
    this._targetGyroYaw = 0;
    this._gyroPitch = 0;
    this._targetGyroPitch = 0;
    this._baseAlpha = null;
    this._baseBeta = null;
    this._lastTickTime = performance.now();
    this._ended = false;
    this._rafCallbacks = [];
    this._rafId = 0;
    this._lastFrame = null;

    window.__setAROrbitTarget = function(x, y, z) {
      if (typeof x === 'number' && typeof y === 'number' && typeof z === 'number') {
        self._targetCenter[0] = x;
        self._targetCenter[1] = y;
        self._targetCenter[2] = z;
      }
    };

    var isRefleksi = (window.location.pathname || '').toLowerCase().indexOf('refleksi') !== -1;
    this._primaryInputSource = {
      handedness: 'none',
      targetRayMode: 'screen',
      targetRaySpace: new XRSpace(),
      gripSpace: new XRSpace(),
      profiles: ['generic-touchscreen', 'generic-trigger'],
      gamepad: null
    };
    this.inputSources = isRefleksi ? [] : [this._primaryInputSource];
    this.trackedSources = [];

    // Ensure WebGL canvases have touch-action: none for uninterrupted 60fps touch dragging
    try {
      var canvases = document.querySelectorAll('canvas');
      for (var ci = 0; ci < canvases.length; ci++) {
        canvases[ci].style.touchAction = 'none';
      }
    } catch (e) {}

    // Touch orbit / pinch / tap-to-select handlers with smooth velocity inertia
    var pointerDownPos = null;
    var activePointerId = null;
    var isDragging = false;
    var lastTouchDist = null;
    var lastMoveTime = 0;

    function isInteractiveElement(el) {
      if (!el || !el.closest) return false;
      return !!el.closest('button, input, select, textarea, a, label, [role="button"]');
    }

    this._onPointerDown = function(e) {
      if (self._ended || isInteractiveElement(e.target)) return;
      if (activePointerId !== null && e.pointerId !== activePointerId) return;
      activePointerId = e.pointerId;
      var now = performance.now();
      pointerDownPos = { x: e.clientX, y: e.clientY, startX: e.clientX, startY: e.clientY, time: now };
      lastMoveTime = now;
      isDragging = false;
      self._velYaw = 0;
      self._velPitch = 0;
    };

    this._onPointerMove = function(e) {
      if (self._ended || !pointerDownPos) return;
      if (activePointerId !== null && e.pointerId !== undefined && e.pointerId !== activePointerId) return;
      var now = performance.now();
      var dt = Math.max(1, Math.min(50, now - lastMoveTime)) / 16.667;
      lastMoveTime = now;

      if (!isDragging) {
        var totalDx = e.clientX - pointerDownPos.startX;
        var totalDy = e.clientY - pointerDownPos.startY;
        if (Math.hypot(totalDx, totalDy) > 2.5) {
          isDragging = true;
          pointerDownPos.x = e.clientX;
          pointerDownPos.y = e.clientY;
        }
        return;
      }

      var dx = e.clientX - pointerDownPos.x;
      var dy = e.clientY - pointerDownPos.y;
      pointerDownPos.x = e.clientX;
      pointerDownPos.y = e.clientY;

      var stepYaw = -dx * 0.0065;
      var stepPitch = dy * 0.006;
      self._targetYaw += stepYaw;
      self._targetPitch = Math.max(-0.25, Math.min(1.38, self._targetPitch + stepPitch));

      // Smooth exponential moving average of angular velocity for release inertia
      var instVelYaw = stepYaw / dt;
      var instVelPitch = stepPitch / dt;
      self._velYaw = self._velYaw * 0.45 + instVelYaw * 0.55;
      self._velPitch = self._velPitch * 0.45 + instVelPitch * 0.55;
    };

    this._onPointerUp = function(e) {
      if (self._ended || !pointerDownPos) return;
      if (activePointerId !== null && e.pointerId !== undefined && e.pointerId !== activePointerId) return;
      var now = performance.now();
      var wasTap = !isDragging && (now - pointerDownPos.time < 500);
      if (now - lastMoveTime > 80) {
        self._velYaw = 0;
        self._velPitch = 0;
      }
      pointerDownPos = null;
      activePointerId = null;
      isDragging = false;
      if (wasTap && !isInteractiveElement(e.target) && self._lastFrame) {
        var evtInit = {
          frame: self._lastFrame,
          inputSource: self._primaryInputSource,
          session: self
        };
        self.dispatchEvent(Object.assign({ type: 'selectstart' }, evtInit));
        self.dispatchEvent(Object.assign({ type: 'select' }, evtInit));
        self.dispatchEvent(Object.assign({ type: 'selectend' }, evtInit));
      }
    };

    this._onTouchMove = function(e) {
      if (self._ended) return;
      if (e.touches && e.touches.length === 2) {
        var dx = e.touches[0].clientX - e.touches[1].clientX;
        var dy = e.touches[0].clientY - e.touches[1].clientY;
        var dist = Math.hypot(dx, dy);
        if (lastTouchDist !== null) {
          var delta = lastTouchDist - dist;
          self._targetDistance = Math.max(0.25, Math.min(4.0, self._targetDistance + delta * 0.004));
        }
        lastTouchDist = dist;
        pointerDownPos = null;
        activePointerId = null;
        isDragging = false;
        self._velYaw = 0;
        self._velPitch = 0;
      } else {
        lastTouchDist = null;
      }
    };

    this._onTouchEnd = function() {
      lastTouchDist = null;
    };

    this._onDeviceOrientation = function(e) {
      if (self._ended || e.alpha === null || e.beta === null) return;
      if (isDragging) return; // Avoid sensor jitter fighting active touch rotation
      if (self._baseAlpha === null) {
        self._baseAlpha = e.alpha;
        self._baseBeta = e.beta;
      }
      var dAlpha = ((e.alpha - self._baseAlpha + 540) % 360) - 180;
      var dBeta = e.beta - self._baseBeta;
      var rawYaw = (dAlpha * Math.PI / 180) * 0.22;
      var rawPitch = Math.max(-0.3, Math.min(0.38, (dBeta * Math.PI / 180) * 0.22));
      // Deadband + low-pass filter to eliminate magnetometer/accelerometer micro-jitter
      if (Math.abs(rawYaw - self._targetGyroYaw) > 0.003) {
        self._targetGyroYaw += (rawYaw - self._targetGyroYaw) * 0.18;
      }
      if (Math.abs(rawPitch - self._targetGyroPitch) > 0.003) {
        self._targetGyroPitch += (rawPitch - self._targetGyroPitch) * 0.18;
      }
    };

    window.addEventListener('pointerdown', this._onPointerDown, true);
    window.addEventListener('pointermove', this._onPointerMove, true);
    window.addEventListener('pointerup', this._onPointerUp, true);
    window.addEventListener('pointercancel', this._onPointerUp, true);
    window.addEventListener('touchmove', this._onTouchMove, { passive: true });
    window.addEventListener('touchend', this._onTouchEnd, { passive: true });
    window.addEventListener('deviceorientation', this._onDeviceOrientation, true);

    if (!isRefleksi) {
      [60, 200, 480].forEach(function(delayMs) {
        setTimeout(function() {
          if (!self._ended) {
            self.dispatchEvent({
              type: 'inputsourceschange',
              session: self,
              added: [self._primaryInputSource],
              removed: []
            });
          }
        }, delayMs);
      });
    }

    this._frameCount = 0;
    this._startLoop();
  }

  PolyfillXRSession.prototype = Object.create(SimpleEventTarget.prototype);
  PolyfillXRSession.prototype.constructor = PolyfillXRSession;

  PolyfillXRSession.prototype._computeFrameData = function(nowTime) {
    var now = typeof nowTime === 'number' ? nowTime : performance.now();
    var dt = Math.max(0.001, Math.min(0.05, (now - (this._lastTickTime || now)) / 1000));
    this._lastTickTime = now;

    // Apply smooth rotational inertia when finger is released
    if (Math.abs(this._velYaw) > 0.00005 || Math.abs(this._velPitch) > 0.00005) {
      var frameScale = dt * 60;
      this._targetYaw += this._velYaw * frameScale;
      this._targetPitch = Math.max(-0.25, Math.min(1.38, this._targetPitch + this._velPitch * frameScale));
      var friction = Math.pow(0.90, frameScale);
      this._velYaw *= friction;
      this._velPitch *= friction;
      if (Math.abs(this._velYaw) < 0.00005) this._velYaw = 0;
      if (Math.abs(this._velPitch) < 0.00005) this._velPitch = 0;
    }

    // Frame-rate independent exponential smoothing (damping)
    var smoothFactor = 1 - Math.exp(-16 * dt);
    var gyroSmoothFactor = 1 - Math.exp(-8 * dt);
    this._yaw += (this._targetYaw - this._yaw) * smoothFactor;
    this._pitch += (this._targetPitch - this._pitch) * smoothFactor;
    this._distance += (this._targetDistance - this._distance) * smoothFactor;
    this._gyroYaw += (this._targetGyroYaw - this._gyroYaw) * gyroSmoothFactor;
    this._gyroPitch += (this._targetGyroPitch - this._gyroPitch) * gyroSmoothFactor;
    this._target[0] += (this._targetCenter[0] - this._target[0]) * smoothFactor;
    this._target[1] += (this._targetCenter[1] - this._target[1]) * smoothFactor;
    this._target[2] += (this._targetCenter[2] - this._target[2]) * smoothFactor;

    var totalYaw = this._yaw + this._gyroYaw;
    var totalPitch = Math.max(-0.2, Math.min(1.4, this._pitch + this._gyroPitch));
    var tx = this._target[0];
    var ty = this._target[1];
    var tz = this._target[2];

    var horiz = this._distance * Math.cos(totalPitch);
    var eyeX = tx + horiz * Math.sin(totalYaw);
    var eyeY = ty + this._distance * Math.sin(totalPitch);
    var eyeZ = tz + horiz * Math.cos(totalYaw);

    var camWorldMatrix = makeLookAtWorldMatrix([eyeX, eyeY, eyeZ], [tx, ty, tz], [0, 1, 0]);
    var viewTransform = XRRigidTransform.fromMatrix(camWorldMatrix);

    var hitTransform = new XRRigidTransform(
      { x: tx, y: ty, z: tz, w: 1 },
      { x: 0, y: 0, z: 0, w: 1 }
    );

    var aspect = (window.innerWidth || 360) / (window.innerHeight || 640);
    var baseLayer = this.renderState.baseLayer;
    if (baseLayer && baseLayer.framebufferWidth && baseLayer.framebufferHeight) {
      aspect = baseLayer.framebufferWidth / baseLayer.framebufferHeight;
    }
    var projMatrix = makePerspective(60 * Math.PI / 180, aspect, this.renderState.depthNear || 0.02, this.renderState.depthFar || 500);

    return {
      viewTransform: viewTransform,
      hitTransform: hitTransform,
      projMatrix: projMatrix
    };
  };

  PolyfillXRSession.prototype._startLoop = function() {
    var self = this;
    function tick(time) {
      if (self._ended) return;
      self._nativeRaf = window.requestAnimationFrame(tick);
      if (self._rafCallbacks.length === 0) return;

      var data = self._computeFrameData(time);
      var view = {
        eye: 'none',
        projectionMatrix: data.projMatrix,
        transform: data.viewTransform,
        recommendedViewportScale: 1,
        requestViewportScale: function() {}
      };
      var viewerPose = {
        transform: data.viewTransform,
        views: [view],
        emulatedPosition: false
      };
      var hitPose = {
        transform: data.hitTransform,
        emulatedPosition: false
      };

      var frame = {
        session: self,
        predictedDisplayTime: time,
        trackedAnchors: new Set(),
        detectedPlanes: new Set(),
        getViewerPose: function() {
          return viewerPose;
        },
        getPose: function() {
          return {
            transform: data.viewTransform,
            linearVelocity: null,
            angularVelocity: null,
            emulatedPosition: false
          };
        },
        getHitTestResults: function() {
          return [{
            getPose: function() {
              return hitPose;
            },
            createAnchor: function() {
              return Promise.resolve({ anchorSpace: new XRSpace(), delete: function() {} });
            }
          }];
        },
        getHitTestResultsForTransientInput: function() {
          return [];
        },
        createAnchor: function() {
          return Promise.resolve({ anchorSpace: new XRSpace(), delete: function() {} });
        }
      };

      self._lastFrame = frame;
      self._frameCount = (self._frameCount || 0) + 1;
      var cbs = self._rafCallbacks.slice();
      self._rafCallbacks.length = 0;
      for (var i = 0; i < cbs.length; i++) {
        try {
          cbs[i].fn(time, frame);
        } catch (err) {
          console.warn('XR frame callback warning:', err);
        }
      }

      // Automatically trigger initial floor placement in AR once hit-test pose is established
      if (
        (self._frameCount === 10 || self._frameCount === 26) &&
        self.inputSources &&
        self.inputSources.length > 0
      ) {
        var selectEvt = {
          frame: frame,
          inputSource: self._primaryInputSource,
          session: self
        };
        self.dispatchEvent(Object.assign({ type: 'selectstart' }, selectEvt));
        self.dispatchEvent(Object.assign({ type: 'select' }, selectEvt));
        self.dispatchEvent(Object.assign({ type: 'selectend' }, selectEvt));

        // In Dilatasi AR, switch to Eksplorasi mode on initial placement so the 3D Gajah & scale slider are immediately visible
        if (self._frameCount === 26 && (window.location.pathname || '').toLowerCase().indexOf('dilatasi') !== -1) {
          setTimeout(function() {
            try {
              var btns = document.querySelectorAll('button');
              for (var bi = 0; bi < btns.length; bi++) {
                var t = (btns[bi].textContent || '').trim().toLowerCase();
                if (t === 'eksplorasi') {
                  btns[bi].click();
                  break;
                }
              }
            } catch (e) {}
          }, 80);
        }
      }
    }
    this._nativeRaf = window.requestAnimationFrame(tick);
  };

  PolyfillXRSession.prototype.requestAnimationFrame = function(fn) {
    var id = ++this._rafId;
    this._rafCallbacks.push({ id: id, fn: fn });
    return id;
  };

  PolyfillXRSession.prototype.cancelAnimationFrame = function(id) {
    this._rafCallbacks = this._rafCallbacks.filter(function(item) { return item.id !== id; });
  };

  PolyfillXRSession.prototype.updateRenderState = function(state) {
    if (!state) return;
    Object.assign(this.renderState, state);
  };

  PolyfillXRSession.prototype.updateTargetFrameRate = function() {
    return Promise.resolve();
  };

  PolyfillXRSession.prototype.requestReferenceSpace = function(type) {
    return Promise.resolve(new XRReferenceSpace(type));
  };

  PolyfillXRSession.prototype.requestHitTestSource = function() {
    return Promise.resolve({
      cancel: function() {}
    });
  };

  PolyfillXRSession.prototype.requestHitTestSourceForTransientInput = function() {
    return Promise.resolve({
      cancel: function() {}
    });
  };

  PolyfillXRSession.prototype.end = function() {
    if (this._ended) return Promise.resolve();
    this._ended = true;
    if (this._nativeRaf) {
      window.cancelAnimationFrame(this._nativeRaf);
    }
    this._rafCallbacks.length = 0;
    window.removeEventListener('pointerdown', this._onPointerDown, true);
    window.removeEventListener('pointermove', this._onPointerMove, true);
    window.removeEventListener('pointerup', this._onPointerUp, true);
    window.removeEventListener('pointercancel', this._onPointerUp, true);
    window.removeEventListener('touchmove', this._onTouchMove);
    window.removeEventListener('touchend', this._onTouchEnd);
    window.removeEventListener('deviceorientation', this._onDeviceOrientation, true);

    if (window.__activeXRSession === this) {
      window.__activeXRSession = null;
    }
    this.dispatchEvent({ type: 'end', session: this });
    if (window.__arCameraActive) {
      window.__closeARCamera();
    }
    return Promise.resolve();
  };


  // --- 10. Penempatan objek 3D pada QR (mode "Ukuran QR" vs "Layar Penuh") ---
  // Dipanggil oleh layar Pindai QR Android:
  //   window.__arSetMarker(nx, ny, qrW, mode)
  //     nx, ny : pusat QR (0..1) relatif terhadap layar
  //     qrW    : lebar QR (0..1) relatif terhadap lebar layar
  //     mode   : 'qr'   -> objek 3D diperkecil & dipindah tepat di atas QR,
  //                       ukurannya mengikuti ukuran QR di layar
  //              'full' -> tanpa QR, objek 3D tampil besar memenuhi layar
  // Hanya elemen <canvas> 3D yang ditransformasi; panel soal tetap utuh.
  var MARKER_CAL = {
    // cy     = posisi vertikal (0..1) pusat objek utama saat modul di tengah
    // floorY = titik lantai bawaan untuk mode AR Besar (di area yang tidak
    //          tertutup panel soal modul)
    bird: { cy: 0.60, fill: 1.0, floorY: 0.58 },
    refleksi: { cy: 0.36, fill: 1.0, floorY: 0.40 },
    rotasi: { cy: 0.42, fill: 1.0, floorY: 0.55 },
    dilatasi: { cy: 0.50, fill: 1.0, floorY: 0.66 },
    translasi: { cy: 0.52, fill: 1.0, floorY: 0.55 }
  };
  function currentModuleId() {
    var m = /\/(bird|refleksi|translasi|rotasi|dilatasi)\//.exec((window.location.pathname || '').toLowerCase());
    return m ? m[1] : 'bird';
  }
  function findMainCanvas() {
    var best = null, bestArea = 0;
    var list = document.querySelectorAll('canvas');
    for (var i = 0; i < list.length; i++) {
      var r = list[i].getBoundingClientRect();
      var area = (list[i].offsetWidth || r.width) * (list[i].offsetHeight || r.height);
      if (area > bestArea) { bestArea = area; best = list[i]; }
    }
    return best;
  }
  var markerState = { mode: null, centered: false, last: null };

  // --- 9b. Stabilisasi giroskop (3DoF, seperti rotasi kepala di Oculus) ---
  // Saat kamera AR aktif, rotasi HP dibaca dari sensor (deviceorientation) dan
  // lapisan 3D dikoreksi dengan homografi rotasi kamera H = B·Rrelᵀ·A, sehingga
  // objek tetap "menempel" pada titik lantai yang sama walau HP diputar,
  // dimiringkan, atau digeser arah pandangnya. (Perpindahan posisi HP/6DoF
  // memerlukan ARCore dan tidak dapat diukur dari giroskop saja.)
  var GY = { on: false, q: null, ref: null, sm: null, raf: 0, last: 0 };
  function eulerToMat(a, b, g) {
    var d = Math.PI / 180; a *= d; b *= d; g *= d;
    var ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b), cg = Math.cos(g), sg = Math.sin(g);
    // R = Rz(alpha)·Rx(beta)·Ry(gamma)  (perangkat -> bumi, spesifikasi W3C)
    return [
      ca * cg - sa * sb * sg, -sa * cb, ca * sg + sa * sb * cg,
      sa * cg + ca * sb * sg,  ca * cb, sa * sg - ca * sb * cg,
      -cb * sg,                sb,      cb * cg
    ];
  }
  function mmul(A, B) {
    var C = new Array(9);
    for (var i = 0; i < 3; i++) for (var j = 0; j < 3; j++)
      C[i * 3 + j] = A[i * 3] * B[j] + A[i * 3 + 1] * B[3 + j] + A[i * 3 + 2] * B[6 + j];
    return C;
  }
  function mT(A) { return [A[0], A[3], A[6], A[1], A[4], A[7], A[2], A[5], A[8]]; }
  function rotZ(t) { var c = Math.cos(t), s = Math.sin(t); return [c, -s, 0, s, c, 0, 0, 0, 1]; }
  function screenAngle() {
    try { if (screen.orientation && typeof screen.orientation.angle === 'number') return screen.orientation.angle; } catch (e) {}
    return typeof window.orientation === 'number' ? window.orientation : 0;
  }
  function matToQuat(m) {
    var t = m[0] + m[4] + m[8], x, y, z, w, s;
    if (t > 0) { s = Math.sqrt(t + 1) * 2; w = s / 4; x = (m[7] - m[5]) / s; y = (m[2] - m[6]) / s; z = (m[3] - m[1]) / s; }
    else if (m[0] > m[4] && m[0] > m[8]) { s = Math.sqrt(1 + m[0] - m[4] - m[8]) * 2; w = (m[7] - m[5]) / s; x = s / 4; y = (m[1] + m[3]) / s; z = (m[2] + m[6]) / s; }
    else if (m[4] > m[8]) { s = Math.sqrt(1 + m[4] - m[0] - m[8]) * 2; w = (m[2] - m[6]) / s; x = (m[1] + m[3]) / s; y = s / 4; z = (m[5] + m[7]) / s; }
    else { s = Math.sqrt(1 + m[8] - m[0] - m[4]) * 2; w = (m[3] - m[1]) / s; x = (m[2] + m[6]) / s; y = (m[5] + m[7]) / s; z = s / 4; }
    return [x, y, z, w];
  }
  function quatToMat(q) {
    var x = q[0], y = q[1], z = q[2], w = q[3];
    return [1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w),
            2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w),
            2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)];
  }
  function slerp(a, b, t) {
    var d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3];
    if (d < 0) { b = [-b[0], -b[1], -b[2], -b[3]]; d = -d; }
    if (d > 0.9995) {
      var r = [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t];
      var n = Math.hypot(r[0], r[1], r[2], r[3]); return [r[0] / n, r[1] / n, r[2] / n, r[3] / n];
    }
    var th = Math.acos(d), sn = Math.sin(th), wa = Math.sin((1 - t) * th) / sn, wb = Math.sin(t * th) / sn;
    return [a[0] * wa + b[0] * wb, a[1] * wa + b[1] * wb, a[2] * wa + b[2] * wb, a[3] * wa + b[3] * wb];
  }
  window.addEventListener('deviceorientation', function(e) {
    if (e.alpha === null || e.beta === null || e.gamma === null) return;
    // Kerangka layar (memperhitungkan HP vertikal / horizontal)
    var R = mmul(eulerToMat(e.alpha, e.beta, e.gamma), rotZ(-screenAngle() * Math.PI / 180));
    GY.q = matToQuat(R);
    GY.last = Date.now();
    if (!GY.ref) GY.ref = GY.q.slice();
    if (!GY.sm) GY.sm = GY.q.slice();
  }, true);
  function gyroWanted() {
    if (typeof ARC !== 'undefined' && ARC.on) return false;
    return !!window.__arCameraActive && !(markerState.last && markerState.last.mode === 'qr') && GY.q && (Date.now() - GY.last < 5000);
  }
  window.__arRecenter = function() { if (GY.q) { GY.ref = GY.q.slice(); GY.sm = GY.q.slice(); } commitAll(); };
  // Homografi rotasi kamera (piksel layar -> piksel layar), kolom-mayor untuk CSS matrix3d
  function gyroHomography() {
    if (!GY.ref || !GY.sm) return null;
    var W = window.innerWidth, H = window.innerHeight;
    // fokus kamera belakang HP: ~68° pada sisi panjang layar
    var f = (Math.max(W, H) / 2) / Math.tan(34 * Math.PI / 180);
    var cx = W / 2, cy = H / 2;
    var M = mmul(mT(quatToMat(GY.sm)), quatToMat(GY.ref));   // arah lama (perangkat) -> arah sekarang (perangkat)
    var A = [1 / f, 0, -cx / f, 0, -1 / f, cy / f, 0, 0, -1];
    var B = [f, 0, -cx, 0, -f, -cy, 0, 0, -1];
    var Hm = mmul(B, mmul(M, A));
    if (Math.abs(Hm[8]) < 1e-9) return null;
    for (var i = 0; i < 9; i++) Hm[i] /= Hm[8];
    // Objek berada di belakang kamera (HP diputar > 90°): sembunyikan
    var dz = M[6] * 0 + M[7] * 0 + M[8] * -1;
    return { h: Hm, behind: dz > -0.05 };
  }
  // --- Pipa transformasi lapisan 3D: penempatan dasar + koreksi giroskop ---
  function setBase(c, ox, oy, tx, ty, s, useGyro) {
    if (!c) return;
    c.__arBase = { ox: ox, oy: oy, tx: tx, ty: ty, s: s, g: !!useGyro };
    commit(c);
  }
  function clearBase(c) { if (c) { c.__arBase = null; commit(c); } }
  function commit(c) {
    if (typeof ARC !== 'undefined' && ARC.on) { c.style.transform = 'none'; c.style.visibility = ''; return; }
    var b = c.__arBase;
    var parts = '';
    var gy = gyroWanted() ? gyroHomography() : null;
    if (gy && (!b || b.g)) {
      var h = gy.h;
      parts += 'matrix3d(' + [h[0], h[3], 0, h[6], h[1], h[4], 0, h[7], 0, 0, 1, 0, h[2], h[5], 0, h[8]].map(function(v) { return +v.toFixed(6); }).join(',') + ') ';
      c.style.visibility = gy.behind ? 'hidden' : '';
    } else {
      c.style.visibility = '';
    }
    if (b) {
      parts += 'translate(' + (b.tx + b.ox).toFixed(1) + 'px,' + (b.ty + b.oy).toFixed(1) + 'px) scale(' + b.s.toFixed(4) + ') translate(' + (-b.ox).toFixed(1) + 'px,' + (-b.oy).toFixed(1) + 'px)';
    }
    c.style.transformOrigin = '0px 0px';
    c.style.transform = parts.trim();
    // Layar kecil (kanvas dikecilkan agar muat di atas panel, kamera mati):
    // tepi kanvas dibuat memudar ke latar halaman agar tidak tampak "kotak".
    var fade = !window.__arCameraActive && b && b.s < 0.985;
    var mk = fade ? 'linear-gradient(to right,transparent,#000 9%,#000 91%,transparent),linear-gradient(to bottom,transparent,#000 9%,#000 91%,transparent)' : '';
    if (c.__arMask !== mk) {
      c.__arMask = mk;
      c.style.webkitMaskImage = mk; c.style.maskImage = mk;
      c.style.webkitMaskComposite = fade ? 'source-in' : ''; c.style.maskComposite = fade ? 'intersect' : '';
    }
  }
  function commitAll() { var c = findMainCanvas(); if (c) commit(c); }
  // Penghalusan berbasis waktu (konstanta ~40 ms) agar hasilnya sama di HP cepat
  // maupun lambat; diperbarui tiap frame DAN tiap data sensor masuk.
  function gyroStep() {
    try {
      var want = gyroWanted();
      var c = findMainCanvas();
      var now = performance.now();
      var dt = Math.min(0.25, Math.max(0, (now - (GY.t || now)) / 1000)); GY.t = now;
      if (want && c) {
        if (!GY.on) { GY.on = true; GY.ref = GY.q.slice(); GY.sm = GY.q.slice(); }
        GY.sm = slerp(GY.sm, GY.q, 1 - Math.exp(-dt / 0.04));
        c.style.transition = 'none';
        commit(c);
      } else if (GY.on) {
        GY.on = false;
        if (c) { c.style.transition = 'transform 0.25s ease-out'; commit(c); }
      }
    } catch (e) {}
  }
  (function gyroLoop() { gyroStep(); requestAnimationFrame(gyroLoop); })();
  window.addEventListener('deviceorientation', function() { if (GY.on) gyroStep(); }, true);
  window.addEventListener('ar-camera-state', function(ev) {
    // Kamera baru dinyalakan: titik acuan = arah HP saat ini
    if (ev && ev.detail && ev.detail.active && GY.q) { GY.ref = GY.q.slice(); GY.sm = GY.q.slice(); }
    gyroStep();   // kamera dimatikan: koreksi langsung dilepas
  });

  function clearCanvasTransform(c) {
    if (!c) return;
    c.__arBase = null;
    c.style.transform = '';
    c.style.transformOrigin = '';
    c.style.webkitMaskImage = '';
    c.style.maskImage = '';
    c.removeAttribute('data-ar-marker');
  }
  function applyMarker() {
    var st = markerState.last;
    if (!st) return;
    var c = findMainCanvas();
    if (!c) return;
    // Transisi halus saat QR bergerak
    c.style.transition = 'transform 0.22s ease-out';
    c.style.willChange = 'transform';
    var cal = MARKER_CAL[currentModuleId()] || MARKER_CAL.bird;
    if (st.mode !== 'qr') {
      // Mode AR Besar: objek berdiri di "titik lantai". Semakin tinggi titik
      // di layar (semakin jauh di lantai), objek tampil sedikit lebih kecil
      // agar perspektifnya sesuai lantai. Ketuk 2x di lantai untuk memindah.
      var fw = c.offsetWidth || window.innerWidth;
      var fh = c.offsetHeight || window.innerHeight;
      var fl = markerState.floor || { x: 0.5, y: cal.floorY };
      var fs = Math.max(0.6, Math.min(1.0, 0.6 + (fl.y - 0.3) * 1.0));
      var fcx = fw / 2, fcy = fh * cal.cy;
      c.style.webkitMaskImage = '';
      c.style.maskImage = '';
      setBase(c, fcx, fcy, fl.x * window.innerWidth - fcx, fl.y * window.innerHeight - fcy, fs, true);
      c.setAttribute('data-ar-marker', 'full');
      return;
    }
    var W = c.offsetWidth || window.innerWidth;
    var H = c.offsetHeight || window.innerHeight;
    var qrW = (typeof st.qrW === 'number' && st.qrW > 0) ? st.qrW : 0.35;
    var scale = Math.max(0.12, Math.min(1.0, qrW / cal.fill));
    var cx = W / 2;
    var cy = H * cal.cy;
    var tx = st.nx * window.innerWidth - cx;
    var ty = st.ny * window.innerHeight - cy;
    setBase(c, cx, cy, tx, ty, scale, false);
    // Batasi area tampil menjadi "pijakan" bulat seukuran QR (tepi lembut),
    // sehingga lantai/grid tak terbatas tidak membentuk kotak tajam.
    var r0 = (W * 0.46).toFixed(1), r1 = (W * 0.56).toFixed(1);
    var mask = 'radial-gradient(circle at ' + cx.toFixed(1) + 'px ' + cy.toFixed(1) + 'px, #000 0px, #000 ' + r0 + 'px, transparent ' + r1 + 'px)';
    c.style.webkitMaskImage = mask;
    c.style.maskImage = mask;
    c.setAttribute('data-ar-marker', 'qr');
  }
  window.__arSetMarker = function(nx, ny, qrW, mode) {
    try {
      mode = mode === 'full' ? 'full' : 'qr';
      if (!window.__arCameraActive && window.__openARCamera) window.__openARCamera(true);
      // Masukkan modul ke kondisi AR dengan objek di tengah & skala 1;
      // posisi/ukuran di layar diatur oleh transformasi canvas di bawah.
      if (!markerState.centered || markerState.mode !== mode) {
        if (typeof window.__setQRMarkerPose === 'function') {
          window.__setQRMarkerPose(0.5, 0.46, 1);
          markerState.centered = true;
        }
      }
      markerState.mode = mode;
      markerState.last = {
        nx: typeof nx === 'number' ? nx : 0.5,
        ny: typeof ny === 'number' ? ny : 0.5,
        qrW: qrW,
        mode: mode
      };
      document.documentElement.setAttribute('data-ar-marker-mode', mode);
      applyMarker();
      return true;
    } catch (e) {
      return false;
    }
  };
  // Ketuk 2x pada objek/lantai (canvas) di mode AR Besar = pindahkan titik lantai
  var lastTap = null;
  document.addEventListener('pointerup', function(ev) {
    try {
      if (typeof ARC !== 'undefined' && ARC.on) {
        if (!ev.target || ev.target.tagName !== 'CANVAS') return;
        var tn = Date.now();
        if (lastTap && tn - lastTap.t < 450 && Math.abs(ev.clientX - lastTap.x) < 40 && Math.abs(ev.clientY - lastTap.y) < 40) {
          lastTap = null;
          try { window.AndroidBridge.arcoreRequestHit(ev.clientX / window.innerWidth, ev.clientY / window.innerHeight); } catch (e2) {}
          return;
        }
        lastTap = { t: tn, x: ev.clientX, y: ev.clientY };
        return;
      }
      var camFree = !markerState.last && !!window.__arCameraActive;
      if (!camFree && (!markerState.last || markerState.last.mode !== 'full')) return;
      if (!ev.target || ev.target.tagName !== 'CANVAS') return;
      var now = Date.now();
      if (lastTap && now - lastTap.t < 450 && Math.abs(ev.clientX - lastTap.x) < 40 && Math.abs(ev.clientY - lastTap.y) < 40) {
        markerState.floor = {
          x: Math.max(0.12, Math.min(0.88, ev.clientX / window.innerWidth)),
          y: Math.max(0.3, Math.min(0.85, ev.clientY / window.innerHeight))
        };
        lastTap = null;
        // Titik lantai baru = acuan giroskop baru (objek ditancapkan di sini)
        if (GY.q) { GY.ref = GY.q.slice(); GY.sm = GY.q.slice(); }
        if (markerState.last) applyMarker(); else fitCanvasToFreeArea(true);
        return;
      }
      lastTap = { t: now, x: ev.clientX, y: ev.clientY };
    } catch (e) {}
  }, true);
  window.__arResetFloorPoint = function() { markerState.floor = null; applyMarker(); };
  window.__arMarkerState = function() { return { last: markerState.last, floor: markerState.floor, cam: !!window.__arCameraActive }; };
  window.addEventListener('resize', function() { try { applyMarker(); } catch (e) {} });
  // Canvas bisa dibuat ulang oleh modul (mis. ganti level); terapkan ulang.
  setInterval(function() {
    if (!markerState.last) return;
    var c = findMainCanvas();
    if (c && !c.getAttribute('data-ar-marker')) applyMarker();
    if (!markerState.centered && typeof window.__setQRMarkerPose === 'function') {
      window.__setQRMarkerPose(0.5, 0.46, 1);
      markerState.centered = true;
    }
  }, 500);



  // --- 10b. Mode normal: objek 3D selalu di area kosong (tidak tertutup soal) ---
  // Mengukur ruang antara header seragam dan tepi atas panel soal di bawah,
  // lalu menggeser (dan bila perlu mengecilkan) canvas 3D agar objek utama
  // berada di tengah ruang kosong itu. Tidak berlaku di mode QR / AR Besar.
  var FIT_CAL = {
    // cy = pusat vertikal objek (pecahan tinggi layar) sebelum digeser
    // h  = tinggi objek utama (pecahan tinggi layar)
    bird: { cy: 0.48, h: 0.30 },
    refleksi: { cy: 0.38, h: 0.30 },
    rotasi: { cy: 0.43, h: 0.18 },
    dilatasi: { cy: 0.47, h: 0.22 },
    translasi: { cy: 0.52, h: 0.26 }
  };
  function isShown(el) {
    if (!el) return false;
    var cs = getComputedStyle(el);
    if (cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity) === 0) return false;
    var r = el.getBoundingClientRect();
    return r.width > 0 && r.height > 0;
  }
  function fitCanvasToFreeArea(force) {
    if (markerState.last) return;
    var c = findMainCanvas();
    if (!c) return;
    var cal = FIT_CAL[currentModuleId()];
    if (!cal) return;
    var W = window.innerWidth, H = window.innerHeight;
    var top = 0;
    var head = document.getElementById('ar-head');
    if (head && isShown(head)) top = head.getBoundingClientRect().bottom;
    var bottom = H;
    var hideUi = document.documentElement.classList.contains('ar-hide-ui');
    if (!hideUi) {
      var panels = document.querySelectorAll('.ar-panel, .ar-pill');
      for (var i = 0; i < panels.length; i++) {
        var p = panels[i];
        if (!isShown(p)) continue;
        var r = p.getBoundingClientRect();
        // Panel yang menempel di bagian bawah layar (panel soal / tombol jawaban)
        if (r.top > H * 0.3 && r.bottom > H * 0.7 && r.width > W * 0.45) bottom = Math.min(bottom, r.top);
      }
      // Panel kecil di atas (mis. kartu cermin/misi) juga dihitung sebagai batas atas
      for (var j = 0; j < panels.length; j++) {
        var q = panels[j];
        if (!isShown(q)) continue;
        var rq = q.getBoundingClientRect();
        if (rq.top < H * 0.35 && rq.bottom < H * 0.68 && rq.width > W * 0.45) top = Math.max(top, rq.bottom);
      }
    }
    var freeH = Math.max(80, bottom - top - 16);
    var freeCenter = top + 8 + freeH / 2;
    var need = cal.h * H * 1.25;
    var scale = Math.max(0.55, Math.min(1, freeH / need));
    var ox = (c.offsetWidth || W) / 2, oy = cal.cy * (c.offsetHeight || H);
    var tx = 0, ty = freeCenter - cal.cy * H;
    // Mode kamera: titik lantai pilihan siswa (ketuk 2x) menjadi pusat objek
    if (window.__arCameraActive && markerState.floor) {
      tx = markerState.floor.x * W - ox;
      ty = markerState.floor.y * H - oy;
    }
    var key = [ox, oy, tx, ty, scale].map(function(v) { return v.toFixed(1); }).join(',');
    if (force || c.__arFitKey !== key || !c.__arBase) {
      c.__arFitKey = key;
      if (!GY.on) c.style.transition = 'transform 0.35s ease-out';
      setBase(c, ox, oy, tx, ty, scale, true);
    }
  }
  setInterval(function() { try { fitCanvasToFreeArea(); } catch (e) {} }, 400);


  // --- 12. ARCore (6DoF): objek benar-benar menempel di lantai ---
  // Aplikasi Android menjalankan ARCore (kamera + pelacakan posisi & lantai).
  // Tiap frame, pose kamera ARCore dibaca lewat AndroidBridge.arcoreFrame()
  // dan kamera 3D modul ditempatkan sesuai pose itu relatif terhadap jangkar
  // di lantai nyata (lewat hook pada WebGLRenderer.render tiap modul).
  // Ukuran & lantai adegan diukur otomatis dari isi adegan, jadi tidak perlu
  // tahu koordinat internal tiap modul. Tanpa ARCore -> mode giroskop.
  var ARC = { on: false, f: null, aid: -1, H: null, psi: 0, G: null, k: 1, w: 1, saved: null, cam: null, scene: null, t: 0, hidden: [] };
  // Ukuran diorama di lantai nyata (meter, sisi terpanjang). Mode ARCore
  // sengaja jauh lebih besar dari mode Pindai QR di buku: paling kecil
  // sebesar meja, bisa diperbesar sampai kira-kira setinggi manusia.
  var AR_SIZE_MIN = 1.2, AR_SIZE_MAX = 2.4, AR_SIZE_KEY = '__arcore_size';
  ARC.size = AR_SIZE_MIN;
  try { var sv = parseFloat(localStorage.getItem(AR_SIZE_KEY)); if (sv >= AR_SIZE_MIN && sv <= AR_SIZE_MAX) ARC.size = sv; } catch (e) {}
  function arSetSize(m) {
    m = Math.max(AR_SIZE_MIN, Math.min(AR_SIZE_MAX, m));
    ARC.size = m;
    if (ARC.G) ARC.k = ARC.w / m;
    try { localStorage.setItem(AR_SIZE_KEY, String(m.toFixed(2))); } catch (e) {}
    arCtlUpdate();
  }
  window.__arcoreSetSize = arSetSize;
  function arcoreSupported() {
    try { return !!(window.AndroidBridge && window.AndroidBridge.arcoreAvailable && window.AndroidBridge.arcoreAvailable()); } catch (e) { return false; }
  }
  function arcorePoll() {
    try {
      var raw = window.AndroidBridge.arcoreFrame();
      ARC.f = raw ? JSON.parse(raw) : null;
    } catch (e) { ARC.f = null; }
  }
  window.__arcoreActive = function() { return ARC.on; };
  window.__arcoreDebug = function() { return { on: ARC.on, G: ARC.G, k: ARC.k, psi: ARC.psi, hidden: ARC.hidden.length, aid: ARC.aid }; };
  // Petunjuk penempatan: teks + tombol "Taruh di sini" (hanya bila ARCore
  // sudah memastikan bidang datar di titik bidik).
  function arHint(show, text, canPlace, searching) {
    var el = document.getElementById('ar-core-hint');
    if (!show) { document.documentElement.removeAttribute('data-arcore-place'); if (el) el.style.display = 'none'; return; }
    if (!el) {
      el = document.createElement('div');
      el.id = 'ar-core-hint';
      el.className = 'ar-ui-keep';
      el.innerHTML = '<div class="ar-core-ring"></div><div class="ar-core-bottom ar-ui-keep">' +
        '<div class="ar-core-text"></div>' +
        '<button type="button" class="ar-core-place ar-ui-keep">Taruh di sini</button></div>';
      document.body.appendChild(el);
      el.querySelector('.ar-core-place').addEventListener('click', function(ev) {
        ev.stopPropagation();
        try { window.AndroidBridge.arcoreRequestHit(0.5, 0.5); } catch (e) {}
      });
    }
    el.querySelector('.ar-core-text').textContent = text;
    el.querySelector('.ar-core-ring').style.display = searching ? '' : 'none';
    document.documentElement.setAttribute('data-arcore-place', '1');
    var b = el.querySelector('.ar-core-place');
    b.disabled = !canPlace;
    b.style.display = canPlace === null ? 'none' : '';
    el.style.display = '';
  }
  // Lingkaran bidik yang rebah mendatar di permukaan (digambar dengan
  // proyeksi kamera ARCore, jadi tampak miring sesuai sudut pandang).
  function arReticle(f) {
    var cv = document.getElementById('ar-core-reticle');
    var show = f && f.tr === 1 && f.v && f.p && f.r && !f.a;
    if (!show) { if (cv) cv.style.display = 'none'; return; }
    if (!cv) {
      cv = document.createElement('canvas');
      cv.id = 'ar-core-reticle';
      cv.className = 'ar-ui-keep';
      document.body.appendChild(cv);
    }
    var W = window.innerWidth, Hh = window.innerHeight, dpr = Math.min(2, window.devicePixelRatio || 1);
    if (cv.width !== Math.round(W * dpr) || cv.height !== Math.round(Hh * dpr)) { cv.width = Math.round(W * dpr); cv.height = Math.round(Hh * dpr); }
    cv.style.display = '';
    var g = cv.getContext('2d');
    g.setTransform(dpr, 0, 0, dpr, 0, 0);
    g.clearRect(0, 0, W, Hh);
    var v = f.v, P = f.p, r = f.r;
    function proj(x, y, z) {
      var dx = x - v[12], dy = y - v[13], dz = z - v[14];
      var cx = v[0] * dx + v[1] * dy + v[2] * dz, cy = v[4] * dx + v[5] * dy + v[6] * dz, cz = v[8] * dx + v[9] * dy + v[10] * dz;
      var w = P[3] * cx + P[7] * cy + P[11] * cz + P[15];
      if (w <= 1e-4) return null;
      var nx = (P[0] * cx + P[4] * cy + P[8] * cz + P[12]) / w, ny = (P[1] * cx + P[5] * cy + P[9] * cz + P[13]) / w;
      return [(nx + 1) / 2 * W, (1 - ny) / 2 * Hh];
    }
    function ring(rad) {
      g.beginPath();
      for (var i = 0; i <= 48; i++) {
        var t = i / 48 * Math.PI * 2, q = proj(r[0] + rad * Math.cos(t), r[1], r[2] + rad * Math.sin(t));
        if (!q) return false;
        if (i) g.lineTo(q[0], q[1]); else g.moveTo(q[0], q[1]);
      }
      g.closePath();
      return true;
    }
    var ok = f.rs === 2, col = ok ? '#22c55e' : '#f59e0b';
    var pulse = 1 + 0.06 * Math.sin(Date.now() / 220);
    g.lineJoin = 'round';
    if (ring(0.16 * pulse)) {
      g.fillStyle = ok ? 'rgba(34,197,94,0.22)' : 'rgba(245,158,11,0.16)'; g.fill();
      g.setLineDash(ok ? [] : [10, 8]);
      g.lineWidth = 7; g.strokeStyle = 'rgba(0,0,0,0.35)'; g.stroke();
      g.lineWidth = 4; g.strokeStyle = col; g.stroke();
      g.setLineDash([]);
    }
    if (ring(0.025)) { g.fillStyle = '#fff'; g.fill(); }
    // empat garis arah di atas bidang
    g.lineWidth = 3; g.strokeStyle = '#fff';
    [[1, 0], [-1, 0], [0, 1], [0, -1]].forEach(function(d) {
      var a = proj(r[0] + d[0] * 0.06, r[1], r[2] + d[1] * 0.06), b = proj(r[0] + d[0] * 0.11, r[1], r[2] + d[1] * 0.11);
      if (a && b) { g.beginPath(); g.moveTo(a[0], a[1]); g.lineTo(b[0], b[1]); g.stroke(); }
    });
  }
  // Kontrol setelah objek ditaruh: ukuran (Meja .. Manusia) & pindahkan.
  function arCtl(show) {
    var el = document.getElementById('ar-core-ctl');
    if (!show) { if (el) el.style.display = 'none'; return; }
    if (!el) {
      el = document.createElement('div');
      el.id = 'ar-core-ctl';
      el.className = 'ar-ui-keep';
      el.innerHTML = '<button type="button" data-k="open" class="ar-core-open ar-ui-keep" aria-label="Ukuran objek">\u2922</button>' +
        '<button type="button" data-k="up" class="ar-ui-keep" aria-label="Perbesar">+</button>' +
        '<div class="ar-core-size ar-ui-keep"></div>' +
        '<button type="button" data-k="down" class="ar-ui-keep" aria-label="Perkecil">\u2212</button>' +
        '<button type="button" data-k="move" class="ar-core-move ar-ui-keep">Pindah</button>';
      document.body.appendChild(el);
      el.classList.add('is-collapsed');
      el.addEventListener('click', function(ev) {
        var b = ev.target && ev.target.closest && ev.target.closest('button'); if (!b) return;
        ev.stopPropagation();
        var k = b.getAttribute('data-k');
        // terbuka sementara; menutup sendiri agar tidak menutupi panel soal
        el.classList.remove('is-collapsed');
        clearTimeout(el.__arT); el.__arT = setTimeout(function() { el.classList.add('is-collapsed'); }, 4000);
        if (k === 'move') el.classList.add('is-collapsed');
        if (k === 'up') arSetSize(ARC.size + 0.3);
        else if (k === 'down') arSetSize(ARC.size - 0.3);
        else if (k === 'move') { try { window.AndroidBridge.arcoreResetAnchor(); } catch (e) {} }
      });
    }
    el.style.display = '';
    arCtlUpdate();
  }
  function arCtlUpdate() {
    var el = document.getElementById('ar-core-ctl'); if (!el) return;
    var m = ARC.size, lab = m <= AR_SIZE_MIN + 0.01 ? 'Meja' : (m >= AR_SIZE_MAX - 0.01 ? 'Manusia' : m.toFixed(1).replace('.', ',') + ' m');
    el.querySelector('.ar-core-size').textContent = lab;
    el.querySelector('[data-k="up"]').disabled = m >= AR_SIZE_MAX - 0.01;
    el.querySelector('[data-k="down"]').disabled = m <= AR_SIZE_MIN + 0.01;
  }
  // Cubit dua jari pada layar = ubah ukuran objek (setelah ditaruh)
  var arPinch = { pts: {}, d0: 0, s0: 0 };
  function pinchDist() { var k = Object.keys(arPinch.pts); if (k.length < 2) return 0; var a = arPinch.pts[k[0]], b = arPinch.pts[k[1]]; return Math.hypot(a[0] - b[0], a[1] - b[1]); }
  document.addEventListener('pointerdown', function(ev) {
    if (!ARC.on || !ARC.G || !ev.target || ev.target.tagName !== 'CANVAS') return;
    arPinch.pts[ev.pointerId] = [ev.clientX, ev.clientY];
    if (Object.keys(arPinch.pts).length === 2) { arPinch.d0 = pinchDist(); arPinch.s0 = ARC.size; }
  }, true);
  document.addEventListener('pointermove', function(ev) {
    if (!arPinch.pts[ev.pointerId]) return;
    arPinch.pts[ev.pointerId] = [ev.clientX, ev.clientY];
    if (Object.keys(arPinch.pts).length === 2 && arPinch.d0 > 20) arSetSize(arPinch.s0 * pinchDist() / arPinch.d0);
  }, true);
  function pinchEnd(ev) { delete arPinch.pts[ev.pointerId]; if (Object.keys(arPinch.pts).length < 2) arPinch.d0 = 0; }
  document.addEventListener('pointerup', pinchEnd, true);
  document.addEventListener('pointercancel', pinchEnd, true);
  // Dekorasi (name "arDeco": pohon, hewan sekitar) tidak ikut menentukan
  // pusat & ukuran diorama; yang jauh dari diorama disembunyikan di AR.
  function decoRoot(o) {
    for (var i = 0; o && i < 8; i++, o = o.parent) if (o.name === 'arDeco') return o;
    return null;
  }
  function measureScene(scene, vp) {
    scene.updateMatrixWorld();
    var boxes = [], hide = [], decos = [];
    scene.traverse(function(o) {
      if (o.name === 'arGround') hide.push(o);
      if (o.name === 'arDeco') decos.push(o);
    });
    scene.traverseVisible(function(o) {
      if (!o.isMesh || !o.geometry || o.name === 'arGround' || o.name === 'arFloorAR' || decoRoot(o)) return;
      var mt = Array.isArray(o.material) ? o.material[0] : o.material;
      if (mt && (mt.visible === false || (mt.transparent && mt.opacity < 0.05))) return;
      var g = o.geometry; if (!g.boundingBox && g.computeBoundingBox) g.computeBoundingBox();
      var b = g.boundingBox; if (!b) return;
      var e = o.matrixWorld.elements, mn = [1e9, 1e9, 1e9], mx = [-1e9, -1e9, -1e9];
      for (var i = 0; i < 8; i++) {
        var x = i & 1 ? b.max.x : b.min.x, y = i & 2 ? b.max.y : b.min.y, z = i & 4 ? b.max.z : b.min.z;
        var w = [e[0] * x + e[4] * y + e[8] * z + e[12], e[1] * x + e[5] * y + e[9] * z + e[13], e[2] * x + e[6] * y + e[10] * z + e[14]];
        for (var a = 0; a < 3; a++) { if (w[a] < mn[a]) mn[a] = w[a]; if (w[a] > mx[a]) mx[a] = w[a]; }
      }
      var hh = mx[1] - mn[1];
      if (hh > 0 && Math.min(mx[0] - mn[0], mx[2] - mn[2]) < 0.02 * hh && hh > 0.5 * Math.max(mx[0] - mn[0], mx[2] - mn[2])) return; // latar/billboard tegak
      if (isFinite(mn[0]) && isFinite(mx[0])) boxes.push({ o: o, mn: mn, mx: mx, ext: Math.max(mx[0] - mn[0], mx[2] - mn[2]), nar: Math.min(mx[0] - mn[0], mx[2] - mn[2]) });
    });
    if (!boxes.length) return null;
    // Bidang datar raksasa (tanah lingkungan) disembunyikan di AR & tidak
    // ikut dihitung: yang tampil hanya diorama/papan di atas lantai nyata.
    boxes.forEach(function(b) { b.h = b.mx[1] - b.mn[1]; b.flat = b.h < 0.03 * b.ext; });
    // Hanya benda yang terlihat di pandangan awal modul (pohon jauh di hutan diabaikan)
    if (vp) {
      var inView = boxes.filter(function(b) {
        var x = (b.mn[0] + b.mx[0]) / 2, y = (b.mn[1] + b.mx[1]) / 2, z = (b.mn[2] + b.mx[2]) / 2;
        var w = vp[3] * x + vp[7] * y + vp[11] * z + vp[15];
        if (w <= 0) return false;
        var nx = (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / w, ny = (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / w;
        return Math.abs(nx) < 1.05 && Math.abs(ny) < 1.05;
      });
      if (inView.length) {
        boxes.forEach(function(b) { if (inView.indexOf(b) < 0 && b.flat) inView.push(b); }); // tanah ikut dinilai (lalu disembunyikan bila raksasa)
        boxes = inView;
      }
    }
    var solid = boxes.filter(function(b) { return !b.flat; });
    var sw = 0;
    solid.forEach(function(b) { sw = Math.max(sw, b.ext); });
    if (!solid.length) sw = boxes.reduce(function(a, b) { return Math.min(a, b.ext); }, 1e9);
    var rest = boxes.filter(function(b) {
      // garis sumbu/putus-putus (panjang tapi sempit) TIDAK disembunyikan
      if (b.flat && b.ext > 3 * sw) { if (b.nar > 0.5 * b.ext && b.o) hide.push(b.o); return false; }
      return true;
    });
    var mn = [1e9, 1e9, 1e9], mx = [-1e9, -1e9, -1e9];
    rest.forEach(function(b) { for (var a = 0; a < 3; a++) { mn[a] = Math.min(mn[a], b.mn[a]); mx[a] = Math.max(mx[a], b.mx[a]); } });
    var width = Math.max(1e-4, Math.max(mx[0] - mn[0], mx[2] - mn[2]));
    var G = [(mn[0] + mx[0]) / 2, mn[1], (mn[2] + mx[2]) / 2];
    decos.forEach(function(d) {
      var e = d.matrixWorld.elements;
      if (Math.hypot(e[12] - G[0], e[14] - G[2]) > 0.95 * width) hide.push(d);
    });
    return { G: G, width: width, hide: hide, n: rest.length };
  }
  function inv4(m) {
    var a = m, o = new Array(16);
    var b00 = a[0] * a[5] - a[1] * a[4], b01 = a[0] * a[6] - a[2] * a[4], b02 = a[0] * a[7] - a[3] * a[4],
        b03 = a[1] * a[6] - a[2] * a[5], b04 = a[1] * a[7] - a[3] * a[5], b05 = a[2] * a[7] - a[3] * a[6],
        b06 = a[8] * a[13] - a[9] * a[12], b07 = a[8] * a[14] - a[10] * a[12], b08 = a[8] * a[15] - a[11] * a[12],
        b09 = a[9] * a[14] - a[10] * a[13], b10 = a[9] * a[15] - a[11] * a[13], b11 = a[10] * a[15] - a[11] * a[14];
    var d = b00 * b11 - b01 * b10 + b02 * b09 + b03 * b08 - b04 * b07 + b05 * b06; if (!d) return null; d = 1 / d;
    o[0] = (a[5] * b11 - a[6] * b10 + a[7] * b09) * d; o[1] = (a[2] * b10 - a[1] * b11 - a[3] * b09) * d;
    o[2] = (a[13] * b05 - a[14] * b04 + a[15] * b03) * d; o[3] = (a[10] * b04 - a[9] * b05 - a[11] * b03) * d;
    o[4] = (a[6] * b08 - a[4] * b11 - a[7] * b07) * d; o[5] = (a[0] * b11 - a[2] * b08 + a[3] * b07) * d;
    o[6] = (a[14] * b02 - a[12] * b05 - a[15] * b01) * d; o[7] = (a[8] * b05 - a[10] * b02 + a[11] * b01) * d;
    o[8] = (a[4] * b10 - a[5] * b08 + a[7] * b06) * d; o[9] = (a[1] * b08 - a[0] * b10 - a[3] * b06) * d;
    o[10] = (a[12] * b04 - a[13] * b02 + a[15] * b00) * d; o[11] = (a[9] * b02 - a[8] * b04 - a[11] * b00) * d;
    o[12] = (a[5] * b07 - a[4] * b09 - a[6] * b06) * d; o[13] = (a[0] * b09 - a[1] * b07 + a[2] * b06) * d;
    o[14] = (a[13] * b01 - a[12] * b03 - a[14] * b00) * d; o[15] = (a[8] * b03 - a[9] * b01 + a[10] * b00) * d;
    return o;
  }
  function arRestoreCamera() {
    var c = ARC.cam;
    if (c && ARC.saved) {
      c.position.fromArray(ARC.saved.p); c.quaternion.fromArray(ARC.saved.q);
      if (c.updateProjectionMatrix) c.updateProjectionMatrix();
    }
    if (ARC.scene) ARC.scene.visible = true;
    ARC.hidden.forEach(function(o) { o.visible = o.userData.__arWasVisible !== false; });
    ARC.hidden = []; ARC.saved = null; ARC.cam = null; ARC.G = null; ARC.aid = -1;
  }
  // --- 13. Lantai rumput + tanah: tanah cokelat tiap modul diganti campuran ---
  // rumput ("Whispering Meadow", public/grass-floor.jpg) dan tanah ("Low Poly
  // Earth Patch", public/earth-floor.jpg). Keduanya ubin tanpa sambungan;
  // pencampurnya derau fbm berbasis posisi dunia di shader, jadi bercak tanah
  // berbeda-beda bentuk/ukurannya dan tidak berulang. Material tanah dikenali
  // dari warnanya per modul; ukuran ubin = 1/8 lebar tanah terkecil.
  var GRASS = { img: null, earth: null, ready: false, Tex: null, n: 0, t: 0, tile: { dilatasi: 4 }, flat: null, Plane: null,
    flatCfg: { dilatasi: { x: 2.5, y: -2.5, r: 17 }, refleksi: { x: 0, y: -0.5, r: 16.5 }, bird: { x: 0, y: 0, r: 17 },
      // Translasi: petak tanah 30/96 = 0,31 > lebar papan; area rata dilebarkan agar segitiga
      // tanah di sekitar papan tidak ikut miring dan menutupi garis kisi
      translasi: { x: 0, y: 0, r: 1.1 } },
    ref: null, rootInv: null, rootUp: null, rootScale: 1, ground: {
    bird: [0x8b5a2b], dilatasi: [0x7a5a3a], rotasi: [0x7d5d3d], translasi: [0x8a6240],
    refleksi: [0x6c9a46, 0x7f9a4e, 0x94905a, 0xa7875c]
  } };
  window.__arGrassDebug = function() { return { blades: BLADES.mesh ? BLADES.mesh.geometry.attributes.position.count / 3 : 0, ready: GRASS.ready, tex: !!GRASS.Tex, plane: !!GRASS.Plane, flat: GRASS.flat, n: GRASS.n, mod: currentModuleId() }; };
  function grassColorMatch(m, list) {
    if (!m || !m.color || !m.isMeshStandardMaterial) return false;
    var h = m.color.getHex ? (m.color.getHexString ? parseInt(m.color.getHexString(), 16) : m.color.getHex()) : -1;
    for (var i = 0; i < list.length; i++) {
      var c = list[i];
      if (Math.abs(((h >> 16) & 255) - ((c >> 16) & 255)) <= 3 && Math.abs(((h >> 8) & 255) - ((c >> 8) & 255)) <= 3 && Math.abs((h & 255) - (c & 255)) <= 3) return true;
    }
    return false;
  }
  // Campur tanah ke rumput: topeng derau fbm dari posisi dunia (xz / skala).
  // Perbukitan (naik-turun kontur) di luar area papan: area dalam radius
  // uArFlat.z dari pusat papan tetap rata (koordinat & objek di y = 0 benar),
  // lalu bukit naik perlahan sampai 1,7x radius. Tinggi dari derau 2 oktaf.
  var AR_GLSL_NOISE =
    'varying vec3 vArW;\nuniform vec3 uArFlat;\nuniform vec2 uArHill;\nuniform mat4 uArRoot;\nuniform vec3 uArUp;\n' +
    'float arH(vec2 p){ vec3 p3 = fract(vec3(p.xyx) * 0.1031); p3 += dot(p3, p3.yzx + 33.33); return fract((p3.x + p3.y) * p3.z); }\n' +
    'float arN(vec2 p){ vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);' +
    ' return mix(mix(arH(i), arH(i + vec2(1.0, 0.0)), f.x), mix(arH(i + vec2(0.0, 1.0)), arH(i + vec2(1.0, 1.0)), f.x), f.y); }\n' +
    'float arF(vec2 p){ float v = 0.0, a = 0.55; for (int k = 0; k < 4; k++) { v += a * arN(p); p = p * 2.03 + vec2(17.3, 9.1); a *= 0.5; } return v; }\n' +
    'float arHt(vec2 w){ if (uArHill.x <= 0.0) return 0.0; float d = length(w - uArFlat.xy);' +
    ' float m = smoothstep(uArFlat.z, uArFlat.z * 1.7, d); if (m <= 0.0) return 0.0;' +
    ' vec2 q = w / uArHill.y; float h = arN(q) * 0.65 + arN(q * 2.07 + vec2(3.7, 1.3)) * 0.35;' +
    ' return m * uArHill.x * smoothstep(0.3, 0.85, h); }\n';
  // Semua dihitung di ruang lokal grup papan (uArRoot = invers matriks dunia
  // grup, diperbarui tiap frame): pola & bukit menempel pada papan walau
  // modul memperbesar/menggeser grupnya (zoom Koordinat).
  function grassMixShader(m, earthTex, tile) {
    var F = GRASS.flat || { x: 0, y: 0, r: 0 };
    var u = { tArEarth: { value: earthTex }, uArPatch: { value: tile * 5.6 }, uArEarthRep: { value: 0.83 },
      uArFlat: { value: { x: F.x, y: F.y, z: F.r } }, uArHill: { value: { x: F.r * 0.3, y: F.r * 1.1 } },
      uArRoot: { value: GRASS.rootInv }, uArUp: { value: GRASS.rootUp },
      uArAlpha: { value: 1 }, uArFadeR: { value: 1e9 } };
    m.userData.__arMixU = u;
    m.customProgramCacheKey = function() { return 'arGrassMix7'; };
    m.onBeforeCompile = function(sh) {
      sh.uniforms.tArEarth = u.tArEarth; sh.uniforms.uArPatch = u.uArPatch; sh.uniforms.uArEarthRep = u.uArEarthRep;
      sh.uniforms.uArFlat = u.uArFlat; sh.uniforms.uArHill = u.uArHill; sh.uniforms.uArRoot = u.uArRoot; sh.uniforms.uArUp = u.uArUp;
      sh.uniforms.uArAlpha = u.uArAlpha; sh.uniforms.uArFadeR = u.uArFadeR;
      sh.vertexShader = AR_GLSL_NOISE + sh.vertexShader.replace('#include <project_vertex>',
        'vec4 arWp = modelMatrix * vec4(transformed, 1.0);\n vArW = (uArRoot * arWp).xyz;\n' +
        ' float arHh = arHt(vArW.xz);\n arWp.xyz += uArUp * arHh;\n vArW.y += arHh;\n' +
        ' vec4 mvPosition = viewMatrix * arWp;\n gl_Position = projectionMatrix * mvPosition;');
      sh.fragmentShader = AR_GLSL_NOISE + 'uniform sampler2D tArEarth;\nuniform float uArPatch;\nuniform float uArEarthRep;\nuniform float uArAlpha;\nuniform float uArFadeR;\n' +
        sh.fragmentShader.replace('#include <normal_fragment_maps>',
          '#include <normal_fragment_maps>\n' +
          // normal dari kemiringan bukit -> lereng terang/gelap, kontur terbaca
          ' { float arE2 = uArHill.y * 0.04; vec2 aw = vArW.xz;' +
          ' float hx = arHt(aw + vec2(arE2, 0.0)) - arHt(aw - vec2(arE2, 0.0));' +
          ' float hz = arHt(aw + vec2(0.0, arE2)) - arHt(aw - vec2(0.0, arE2));' +
          ' if (abs(hx) + abs(hz) > 1e-6) normal = normalize((viewMatrix * vec4(normalize(vec3(-hx / (2.0 * arE2), 1.0, -hz / (2.0 * arE2))), 0.0)).xyz); }\n'
        ).replace('#include <map_fragment>',
          '#include <map_fragment>\n' +
          '#ifdef USE_MAP\n' +
          ' vec2 arP = vArW.xz / uArPatch;\n' +
          // tepi bercak tegas & bergerigi halus (rumput menjorok), tanah sedikit
          // lebih gelap di tepinya agar tampak berkedalaman
          ' float arR = arF(arP + 0.35 * vec2(arN(arP * 3.1), arN(arP * 3.1 + 5.2))) + 0.05 * (arN(arP * 15.0) - 0.5);\n' +
          ' float arM = smoothstep(0.508, 0.53, arR);\n' +
          // variasi terang-gelap skala besar: pengulangan ubin rumput tidak terlihat
          ' diffuseColor.rgb *= 0.86 + 0.24 * arN(vArW.xz / (uArPatch * 0.45) + vec2(7.1, 2.3));\n' +
          // lapisan detail HD: tekstur yang sama ~3,3x lebih rapat (diputar/digeser),
          // hanya terang-gelapnya (rata-rata luminans rumput 0,29 / tanah 0,13)
          ' vec3 arDg = texture2D(map, mat2(0.94, -0.34, 0.34, 0.94) * vMapUv * 3.27 + vec2(0.13, 0.71)).rgb;\n' +
          ' diffuseColor.rgb *= mix(1.0, clamp(dot(arDg, vec3(0.2126, 0.7152, 0.0722)) / 0.29, 0.55, 1.5), 0.42);\n' +
          // detail rapat kedua (~9,7x) + helai rumput prosedural; memudar di kejauhan
          // (fwidth) agar lantai jauh tidak berkedip/moire
          ' vec2 arQ = vMapUv * 5.3;\n' +
          ' float arNear = 1.0 - smoothstep(0.35, 1.0, length(fwidth(arQ)));\n' +
          ' vec3 arD2 = texture2D(map, mat2(0.6, -0.8, 0.8, 0.6) * arQ + vec2(0.41, 0.17)).rgb;\n' +
          ' diffuseColor.rgb *= mix(1.0, clamp(dot(arD2, vec3(0.2126, 0.7152, 0.0722)) / 0.29, 0.5, 1.6), 0.6 * arNear);\n' +
          ' vec2 arBl = vMapUv * vec2(46.0, 11.0) + vec2(arN(vMapUv * 9.0) * 2.0, 0.0);\n' +
          ' vec2 arBl2 = mat2(0.5, -0.87, 0.87, 0.5) * vMapUv * vec2(39.0, 10.0);\n' +
          ' float arBn = 1.0 - smoothstep(0.45, 1.3, length(fwidth(arBl)));\n' +
          ' float arBlade = 0.5 * (arN(arBl) + arN(arBl2));\n' +
          ' diffuseColor.rgb *= 1.0 + (arBlade - 0.5) * 0.78 * arBn;\n' +
          // lapisan helai ketiga yang lebih halus (tampak saat dekat) + celah gelap di antara helai
          ' vec2 arBl3 = mat2(0.87, 0.5, -0.5, 0.87) * vMapUv * vec2(92.0, 22.0);\n' +
          ' float arBn3 = 1.0 - smoothstep(0.45, 1.3, length(fwidth(arBl3)));\n' +
          ' float arB3 = arN(arBl3);\n' +
          ' diffuseColor.rgb *= 1.0 + (arB3 - 0.5) * 0.7 * arBn3 - 0.1 * smoothstep(0.62, 0.9, 1.0 - arBlade) * arBn;\n' +
          ' vec4 arE = texture2D(tArEarth, vMapUv * uArEarthRep + vec2(0.37, 0.11));\n' +
          ' arE.rgb *= 0.8 + 0.2 * smoothstep(0.52, 0.6, arR);\n' +
          ' vec3 arDe = texture2D(tArEarth, mat2(0.94, 0.34, -0.34, 0.94) * vMapUv * uArEarthRep * 3.27 + vec2(0.61, 0.29)).rgb;\n' +
          ' arE.rgb *= mix(1.0, clamp(dot(arDe, vec3(0.2126, 0.7152, 0.0722)) / 0.13, 0.55, 1.5), 0.38);\n' +
          // tanah: detail rapat kedua, butiran halus & kerikil kecil (memudar di kejauhan)
          ' vec2 arEq = vMapUv * uArEarthRep * 7.1;\n' +
          ' float arEn = 1.0 - smoothstep(0.35, 1.0, length(fwidth(arEq)));\n' +
          ' vec3 arDe2 = texture2D(tArEarth, mat2(0.6, 0.8, -0.8, 0.6) * arEq + vec2(0.27, 0.53)).rgb;\n' +
          ' arE.rgb *= mix(1.0, clamp(dot(arDe2, vec3(0.2126, 0.7152, 0.0722)) / 0.13, 0.5, 1.6), 0.5 * arEn);\n' +
          ' vec2 arGq = vMapUv * 64.0;\n' +
          ' float arGn = 1.0 - smoothstep(0.45, 1.3, length(fwidth(arGq)));\n' +
          ' float arGr = arN(arGq) * 0.6 + arN(arGq * 2.3 + vec2(5.0, 1.0)) * 0.4;\n' +
          ' arE.rgb *= 1.0 + (arGr - 0.5) * 0.5 * arGn;\n' +
          ' vec2 arPq = vMapUv * 26.0 + vec2(3.1, 7.7);\n' +
          ' float arPn = 1.0 - smoothstep(0.35, 1.0, length(fwidth(arPq)));\n' +
          ' float arPb = smoothstep(0.80, 0.86, arN(arPq) * 0.75 + arN(arPq * 3.7) * 0.25);\n' +
          ' arE.rgb = mix(arE.rgb, vec3(0.36, 0.34, 0.31) * (0.75 + 0.5 * arGr), arPb * 0.6 * arPn);\n' +
          // tepi rumput-tanah bergerigi seperti helai yang menjorok
          ' arM = smoothstep(0.508, 0.53, arR + (arBlade - 0.5) * 0.04 * arBn);\n' +
          ' diffuseColor.rgb = mix(diffuseColor.rgb * (1.0 - 0.1 * smoothstep(0.46, 0.52, arR)), arE.rgb, arM);\n' +
          ' diffuseColor.a *= uArAlpha * (1.0 - smoothstep(uArFadeR * 0.7, uArFadeR, length(vArW.xz - uArFlat.xy)));\n' +
          '#endif');
    };
  }
  // Bidang tanah bersegmen sedikit diganti bidang 96x96 agar bisa berbukit
  function grassSubdivide(o, f) {
    var g = o.geometry;
    if (!GRASS.Plane || !g || g.userData.__arHill || !g.attributes.position || g.attributes.position.count > 6000) return;
    if (g.type !== 'PlaneGeometry' && g.type !== 'CircleGeometry') return;
    if (!GRASS.flat || f.w / (GRASS.rootScale || 1) < GRASS.flat.r * 2.2) return;   // seluruhnya di area rata
    var bb = g.boundingBox; if (!bb) return;
    var ng = new GRASS.Plane(bb.max.x - bb.min.x, bb.max.y - bb.min.y, 96, 96);
    ng.translate((bb.max.x + bb.min.x) / 2, (bb.max.y + bb.min.y) / 2, (bb.max.z + bb.min.z) / 2);
    ng.userData.__arHill = true;
    o.geometry = ng;
  }
  function arGrassFloor(scene) {
    var now = Date.now();                     // berbasis waktu: Translasi hanya me-render saat ada perubahan
    if (now - GRASS.t < (GRASS.idle > 4 ? 3000 : 400)) return;   // lambat setelah lantai terpasang
    GRASS.t = now; GRASS.n++;
    var list = GRASS.ground[currentModuleId()];
    if (!list) return;
    if (!GRASS.img) {
      var left = 2, done = function() { if (--left === 0) GRASS.ready = true; };
      GRASS.img = new Image(); GRASS.img.onload = done; GRASS.img.src = '../grass-floor.jpg';
      GRASS.earth = new Image(); GRASS.earth.onload = done; GRASS.earth.src = '../earth-floor.jpg';
    }
    if (!GRASS.ready) return;
    var found = [];
    scene.updateMatrixWorld();
    scene.traverse(function(o) {
      var m = o.material;
      if (!GRASS.Tex && m && m.map && m.map.isTexture) GRASS.Tex = m.map.constructor;
      if (!GRASS.Plane && o.geometry && o.geometry.type === 'PlaneGeometry') GRASS.Plane = o.geometry.constructor;
      if (!o.isMesh || !o.geometry || Array.isArray(m)) return;
      if (m && m.userData && m.userData.__arGrass) {
        if (m.map && m.color.r > 0.99 && m.color.g > 0.99) return;   // masih terpasang
      } else if (!grassColorMatch(m, list)) return;
      var g = o.geometry; if (!g.boundingBox) g.computeBoundingBox();
      var bb = g.boundingBox; if (!bb) return;
      var e = o.matrixWorld.elements;
      var sx = Math.hypot(e[0], e[1], e[2]), sy = Math.hypot(e[4], e[5], e[6]), sz = Math.hypot(e[8], e[9], e[10]);
      var dx = (bb.max.x - bb.min.x) * sx, dy = (bb.max.y - bb.min.y) * sy, dz = (bb.max.z - bb.min.z) * sz;
      var d = [dx, dy, dz].sort(function(a, b) { return b - a; });
      if (d[1] <= 0 || d[2] > 0.25 * d[1]) return;                     // hanya bidang/lempeng datar
      found.push({ o: o, m: m, w: d[0], h: d[1] });
    });
    if (!found.length || !GRASS.Tex) { if (GRASS.applied) GRASS.idle = (GRASS.idle || 0) + 1; return; }
    GRASS.idle = 0; GRASS.applied = true;
    var minW = found.reduce(function(a, f) { return Math.min(a, f.w); }, 1e9);
    var tile = GRASS.tile[currentModuleId()] || minW / 6.4;          // Dilatasi: tanahnya satu bidang raksasa
    if (!GRASS.flat) {
      // ruang acuan = grup induk papan (bidang tanah terkecil)
      var ref = found.filter(function(f) { return f.w === minW; })[0].o;
      GRASS.ref = ref.parent || ref;
      GRASS.rootInv = GRASS.ref.matrixWorld.clone().invert();
      var re = GRASS.ref.matrixWorld.elements;
      GRASS.rootScale = Math.hypot(re[0], re[1], re[2]) || 1;
      GRASS.rootUp = { x: re[4], y: re[5], z: re[6] };
      // area rata = papan; Dilatasi & Refleksi diatur manual (ruang lokal)
      var fc = GRASS.flatCfg[currentModuleId()];
      if (fc) GRASS.flat = fc;
      else {
        var me = ref.matrixWorld.elements, ri = GRASS.rootInv.elements;
        var lx = ri[0] * me[12] + ri[4] * me[13] + ri[8] * me[14] + ri[12];
        var lz = ri[2] * me[12] + ri[6] * me[13] + ri[10] * me[14] + ri[14];
        GRASS.flat = { x: lx, y: lz, r: 0.75 * minW / GRASS.rootScale };   // >= setengah diagonal papan
      }
    }
    tile = tile / (GRASS.rootScale || 1);
    found.forEach(function(f) {
      try { grassSubdivide(f.o, f); } catch (e) {}
      var t = new GRASS.Tex(GRASS.img);
      t.wrapS = t.wrapT = 1000;                                         // RepeatWrapping
      t.repeat.set(Math.max(1, f.w / (tile * GRASS.rootScale)), Math.max(1, f.h / (tile * GRASS.rootScale)));
      t.colorSpace = 'srgb'; t.anisotropy = 16; t.needsUpdate = true;
      if (f.m.map && f.m.userData.__arGrass) f.m.map.dispose();
      var te = new GRASS.Tex(GRASS.earth);
      te.wrapS = te.wrapT = 1000; te.colorSpace = 'srgb'; te.anisotropy = 16; te.needsUpdate = true;
      f.m.map = t; f.m.color.setRGB(1, 1, 1); f.m.roughness = 1;
      grassMixShader(f.m, te, tile);
      f.m.userData.__arGrass = true; f.m.needsUpdate = true;
    });
    try { arBuildBlades(found, minW, tile); } catch (e) {}
    try { arBuildARFloor(found, minW, tile); } catch (e) {}
  }

  // --- Tinggi tanah (bukit) di JS, identik dengan arHt() di shader ---
  function arFr(x) { return x - Math.floor(x); }
  function arHJ(x, y) {
    var a = arFr(x * 0.1031), b = arFr(y * 0.1031), c = arFr(x * 0.1031);
    var d = a * (b + 33.33) + b * (c + 33.33) + c * (a + 33.33);
    a += d; b += d; c += d;
    return arFr((a + b) * c);
  }
  function arNJ(x, y) {
    var ix = Math.floor(x), iy = Math.floor(y), fx = x - ix, fy = y - iy;
    fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
    var a = arHJ(ix, iy), b = arHJ(ix + 1, iy), c = arHJ(ix, iy + 1), d = arHJ(ix + 1, iy + 1);
    return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
  }
  function arSS(e0, e1, x) { var t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0))); return t * t * (3 - 2 * t); }
  // (x, z) dalam ruang lokal grup papan -> tinggi bukit di titik itu
  window.__arGroundH = function(x, z, mod) {
    var F = GRASS.flat || (mod && GRASS.flatCfg[mod]);
    if (!F || !(F.r > 0)) return 0;
    var d = Math.hypot(x - F.x, z - F.y), m = arSS(F.r, F.r * 1.7, d);
    if (m <= 0) return 0;
    var qx = x / (F.r * 1.1), qz = z / (F.r * 1.1);
    var h = arNJ(qx, qz) * 0.65 + arNJ(qx * 2.07 + 3.7, qz * 2.07 + 1.3) * 0.35;
    return m * F.r * 0.3 * arSS(0.3, 0.85, h);
  };

  // --- Rumput 3D: rumpun helai yang berdiri & bergoyang ---
  // Hanya tumbuh di bagian rumput (topeng tanah dihitung di GPU dengan derau
  // yang sama dengan lantai), menjauhi garis kisi agar koordinat terbaca, dan
  // mengikuti tinggi bukit. grid = jarak garis kisi (ruang lokal papan).
  var BLADES = { cfg: {
    bird: { grid: 1, gx: 0, gz: 0, half: 15, outer: 27, h: 0.3 },
    dilatasi: { grid: 1, gx: 2.5, gz: -2.5, half: 15, outer: 27, h: 0.3 },
    refleksi: { grid: 0, gx: 0, gz: -0.5, half: 0, outer: 17, h: 0.22, max: 700 },
    rotasi: { auto: 10.1 }, translasi: { auto: 10.3 }
  }, mesh: null, ground: null, time: { value: 0 } };
  function arBuildBlades(found, minW, tile) {
    var mod = currentModuleId(), C = BLADES.cfg[mod];
    if (!C || BLADES.mesh || !GRASS.ref || !GRASS.flat) return;
    var ref = found.filter(function(f) { return f.w === minW; })[0];
    var rs = GRASS.rootScale || 1, minL = minW / rs;
    var me = ref.o.matrixWorld.elements, ri = GRASS.rootInv.elements;
    var gy = ri[1] * me[12] + ri[5] * me[13] + ri[9] * me[14] + ri[13];
    var bx = ri[0] * me[12] + ri[4] * me[13] + ri[8] * me[14] + ri[12];
    var bz = ri[2] * me[12] + ri[6] * me[13] + ri[10] * me[14] + ri[14];
    var grid, gx, gz, half, outer, H;
    if (C.auto) { grid = minL / C.auto; gx = bx; gz = bz; half = minL * 0.5; outer = minL * 2.4; H = grid * 0.3; }
    else { grid = C.grid; gx = C.gx; gz = C.gz; half = C.half; outer = C.outer; H = C.h; }
    var unit = grid || 1;
    var cap = C.max || 2500, sp = unit * 0.35, area = Math.PI * outer * outer;
    if (area / (sp * sp) > cap) sp = Math.sqrt(area / cap);
    var seed = 7;
    function rnd() { seed = (seed * 16807) % 2147483647; return seed / 2147483647; }
    var pos = [], col = [], root = [], nrm = [];
    var Fc = GRASS.flat;
    for (var x = gx - outer; x < gx + outer; x += sp) {
      for (var z = gz - outer; z < gz + outer; z += sp) {
        var px = x + (rnd() - 0.5) * sp, pz = z + (rnd() - 0.5) * sp;
        if (Math.hypot(px - Fc.x, pz - Fc.y) > outer) continue;
        if (grid > 0) {
          var inGrid = Math.abs(px - gx) < half + grid * 0.15 && Math.abs(pz - gz) < half + grid * 0.15;
          if (inGrid) {
            var ux = arFr((px - gx) / grid), uz = arFr((pz - gz) / grid);
            var dl = Math.min(ux, 1 - ux, uz, 1 - uz);
            if (dl < 0.2) continue;                                       // jauhi garis kisi
          }
        }
        var y = gy + window.__arGroundH(px, pz, mod) + H * 0.02;
        var hs = H * (0.65 + rnd() * 0.7), shade = 0.8 + rnd() * 0.35;
        for (var k = 0; k < 3; k++) {
          var a = rnd() * Math.PI * 2, w = hs * 0.028, lean = (0.25 + rnd() * 0.35) * hs;
          var ox = (rnd() - 0.5) * sp * 0.35, oz = (rnd() - 0.5) * sp * 0.35;
          var cx = px + ox, cz = pz + oz;
          var nx = Math.cos(a), nz = Math.sin(a);              // arah lebar helai
          var lx = -nz, lz = nx;                               // arah melengkung
          var mx = cx + lx * lean * 0.35, mz = cz + lz * lean * 0.35, my = y + hs * 0.6;
          var tx = cx + lx * lean, tz = cz + lz * lean, ty = y + hs;
          var b0 = [cx - nx * w, y, cz - nz * w], b1 = [cx + nx * w, y, cz + nz * w];
          var m0 = [mx - nx * w * 0.7, my, mz - nz * w * 0.7], m1 = [mx + nx * w * 0.7, my, mz + nz * w * 0.7];
          var tp = [tx, ty, tz];
          var tri = [b0, b1, m1, b0, m1, m0, m0, m1, tp], top = [0, 0, 0.6, 0, 0.6, 0.6, 0.6, 0.6, 1];
          var br = 0.15 * shade, bg = 0.31 * shade, bb = 0.05 * shade;
          var tr = 0.4 * shade, tg = 0.66 * shade, tb = 0.14 * shade;
          for (var v = 0; v < 9; v++) {
            var q = tri[v], f = top[v];
            pos.push(q[0], q[1], q[2]);
            col.push(br + (tr - br) * f, bg + (tg - bg) * f, bb + (tb - bb) * f);
            root.push(px, pz, f); nrm.push(0, 1, 0);
          }
        }
      }
    }
    if (!pos.length) return;
    var BG = Object.getPrototypeOf(GRASS.Plane.prototype).constructor;
    var BA = ref.o.geometry.attributes.position.constructor;
    var g = new BG();
    g.setAttribute('position', new BA(new Float32Array(pos), 3));
    g.setAttribute('color', new BA(new Float32Array(col), 3));
    g.setAttribute('normal', new BA(new Float32Array(nrm), 3));
    g.setAttribute('arRoot', new BA(new Float32Array(root), 3));
    var m = new ref.m.constructor({ vertexColors: true, roughness: 1, metalness: 0, side: 2 });
    var u = ref.m.userData.__arMixU;
    m.customProgramCacheKey = function() { return 'arBlades3'; };
    m.onBeforeCompile = function(sh) {
      sh.uniforms.uArPatch = u.uArPatch; sh.uniforms.uArTime = BLADES.time;
      sh.uniforms.uArGrid = { value: unit }; sh.uniforms.uArH = { value: H };
      sh.uniforms.uArFlat = u.uArFlat; sh.uniforms.uArHill = u.uArHill;
      sh.vertexShader = AR_GLSL_NOISE.replace('varying vec3 vArW;\n', '') +
        'attribute vec3 arRoot;\nuniform float uArPatch;\nuniform float uArTime;\nuniform float uArGrid;\nuniform float uArH;\n' +
        sh.vertexShader.replace('#include <begin_vertex>',
          '#include <begin_vertex>\n' +
          // tidak tumbuh di bercak tanah (topeng sama dengan lantai)
          ' vec2 arP = arRoot.xy / uArPatch;\n' +
          ' float arR = arF(arP + 0.35 * vec2(arN(arP * 3.1), arN(arP * 3.1 + 5.2))) + 0.05 * (arN(arP * 15.0) - 0.5);\n' +
          ' float arKeep = 1.0 - smoothstep(0.49, 0.515, arR);\n' +
          ' float arTop = arRoot.z;\n' +
          ' transformed.y = mix(transformed.y - uArH * 1.8, transformed.y, arKeep);\n' +
          // goyangan angin di ujung helai
          ' float arW = sin(uArTime * 1.7 + arRoot.x * 2.3 / uArGrid + arRoot.y * 1.7 / uArGrid);\n' +
          ' transformed.x += arTop * arW * uArH * 0.16;\n' +
          ' transformed.z += arTop * cos(uArTime * 1.3 + arRoot.x * 1.1 / uArGrid) * uArH * 0.1;\n');
      // kedua sisi helai diterangi seperti lantai (normal selalu ke atas)
      sh.fragmentShader = sh.fragmentShader.replace('#include <normal_fragment_begin>',
        '#include <normal_fragment_begin>\n normal = normalize((viewMatrix * vec4(0.0, 1.0, 0.0, 0.0)).xyz);');
    };
    var mesh = new ref.o.constructor(g, m);
    mesh.name = 'arBlades'; mesh.frustumCulled = false; mesh.castShadow = false; mesh.receiveShadow = true;
    GRASS.ref.add(mesh);
    BLADES.mesh = mesh; BLADES.ground = ref.o;
  }
  function arBladesTick() {
    if (!BLADES.mesh) return;
    BLADES.time.value = performance.now() / 1000;
    var vis = true;
    for (var o = BLADES.ground; o; o = o.parent) if (!o.visible) { vis = false; break; }
    BLADES.mesh.visible = vis && !(ARC && ARC.on);
  }


  // --- Alas tanah AR yang seragam di semua modul ---
  // Saat kamera AR aktif, tanah bawaan tiap modul disembunyikan dan diganti satu
  // alas rumput+tanah tembus pandang (±50%) dengan tepi memudar melingkar di
  // sekitar papan (gaya Refleksi), datar tanpa bukit.
  var ARFLOOR = { cfg: {
    bird: { x: 0, z: 0, r: 19 }, dilatasi: { x: 2.5, z: -2.5, r: 19 }, refleksi: { x: 0, z: -0.5, r: 15.5 },
    rotasi: { auto: 1.25 }, translasi: { auto: 1.35 }
  }, mesh: null, grounds: [], alpha: 0.5 };
  function arBuildARFloor(found, minW, tile) {
    var mod = currentModuleId(), C = ARFLOOR.cfg[mod];
    found.forEach(function(f) { if (ARFLOOR.grounds.indexOf(f.o) < 0) ARFLOOR.grounds.push(f.o); });
    if (!C || ARFLOOR.mesh || !GRASS.ref || !GRASS.flat) return;
    var ref = found.filter(function(f) { return f.w === minW; })[0];
    var rs = GRASS.rootScale || 1, minL = minW / rs;
    var me = ref.o.matrixWorld.elements, ri = GRASS.rootInv.elements;
    var gy = ri[1] * me[12] + ri[5] * me[13] + ri[9] * me[14] + ri[13];
    var cx = C.auto ? GRASS.flat.x : C.x, cz = C.auto ? GRASS.flat.y : C.z, R = C.auto ? minL * C.auto : C.r;
    var g = new GRASS.Plane(R * 2, R * 2, 1, 1);
    g.rotateX(-Math.PI / 2);
    var t = new GRASS.Tex(GRASS.img);
    t.wrapS = t.wrapT = 1000; t.repeat.set(R * 2 / tile, R * 2 / tile);
    t.colorSpace = 'srgb'; t.anisotropy = 16; t.needsUpdate = true;
    var te = new GRASS.Tex(GRASS.earth);
    te.wrapS = te.wrapT = 1000; te.colorSpace = 'srgb'; te.anisotropy = 16; te.needsUpdate = true;
    var m = new ref.m.constructor({ map: t, roughness: 1, metalness: 0, transparent: true, depthWrite: false });
    grassMixShader(m, te, tile);
    var u = m.userData.__arMixU;
    u.uArFlat.value = { x: cx, y: cz, z: 0 };
    u.uArHill.value = { x: 0, y: 1 };                        // datar: lantai nyata rata
    u.uArAlpha.value = ARFLOOR.alpha; u.uArFadeR.value = R;
    m.customProgramCacheKey = function() { return 'arFloorAR1'; };
    var mesh = new ref.o.constructor(g, m);
    mesh.name = 'arFloorAR'; mesh.position.set(cx, gy + 0.0005 * R, cz);
    mesh.renderOrder = -1; mesh.receiveShadow = true; mesh.frustumCulled = false; mesh.visible = false;
    GRASS.ref.add(mesh);
    ARFLOOR.mesh = mesh;
  }
  function arFloorTick() {
    if (!ARFLOOR.mesh) return;
    var on = !!window.__arCameraActive;
    ARFLOOR.mesh.visible = on;
    ARFLOOR.grounds.forEach(function(o) {
      if (on) { if (o.userData.__arFloorHid !== true) { o.userData.__arFloorWas = o.visible; o.userData.__arFloorHid = true; } o.visible = false; }
      else if (o.userData.__arFloorHid) { o.visible = o.userData.__arFloorWas !== false; o.userData.__arFloorHid = false; }
    });
  }
  // --- Tulisan 3D mencolok (angka koordinat mudah dihitung) ---
  // Teks troika: tepi hitam tebal; angka dicetak tebal & selalu di atas rumput.
  // Angka berwarna pucat/gelap -> putih; warna sumbu yang sudah cerah dipertahankan.
  var TXT = { t: 0 };
  function arTxtVivid(c) {
    var h = typeof c === 'string' ? (c.charAt(0) === '#' && c.length === 7 ? parseInt(c.slice(1), 16) : -1) : (typeof c === 'number' ? c : -1);
    if (h < 0) return false;
    var r = ((h >> 16) & 255) / 255, g = ((h >> 8) & 255) / 255, b = (h & 255) / 255;
    var mx = Math.max(r, g, b), mn = Math.min(r, g, b);
    return mx > 0.6 && (mx - mn) / (mx || 1) > 0.45;
  }
  function arTextPop(scene) {
    var now = performance.now();
    if (now - TXT.t < 1500) return;
    TXT.t = now;
    scene.traverse(function(o) {
      if (typeof o.text !== 'string' || typeof o.sync !== 'function') return;
      var key = o.text + '|' + o.color;
      if (o.userData.__arTxt === key) return;
      var t = o.text.trim(), num = /^[-+]?\d+(\.\d+)?$/.test(t) || /^\(?-?\d+\s*,\s*-?\d+\)?$/.test(t);
      if (num) {
        o.color = 0xffe600;                                   // kuning terang, seragam di semua modul
        o.fontWeight = 'bold';
        o.outlineWidth = '14%';
        if (!o.userData.__arTxtBig && typeof o.fontSize === 'number') { o.fontSize *= 1.35; o.userData.__arTxtBig = true; }
        o.renderOrder = 1000;
        try { if (o.material && !Array.isArray(o.material)) { o.material.depthTest = false; } } catch (e) {}
      } else if (!o.outlineWidth) {
        o.outlineWidth = '10%';
      }
      o.outlineColor = 0x000000;
      o.userData.__arTxt = o.text + '|' + o.color;
      try { o.sync(); } catch (e) {}
    });
  }
  // Dipanggil dari WebGLRenderer.render setiap modul (disisipkan apply_ar_theme.py)
  window.__arRenderHook = function(scene, camera, renderer) {
    try { if (!renderer || !renderer.getRenderTarget || renderer.getRenderTarget() === null) perfHook(renderer); } catch (e) {}
    try { if (scene && scene.isScene && (!renderer || !renderer.getRenderTarget || renderer.getRenderTarget() === null)) arGrassFloor(scene); } catch (e) {}
    try { arBladesTick(); } catch (e) {}
    try { arFloorTick(); } catch (e) {}
    try { if (scene && scene.isScene) arTextPop(scene); } catch (e) {}
    try { if (GRASS.ref && GRASS.rootInv) { GRASS.ref.updateWorldMatrix(true, false); GRASS.rootInv.copy(GRASS.ref.matrixWorld).invert(); var ue = GRASS.ref.matrixWorld.elements; GRASS.rootUp.x = ue[4]; GRASS.rootUp.y = ue[5]; GRASS.rootUp.z = ue[6]; } } catch (e) {}
    try {
      if (!ARC.on || !camera || !camera.isPerspectiveCamera || !scene || !scene.isScene) return;
      if (renderer && renderer.getRenderTarget && renderer.getRenderTarget() !== null) return;
      var f = ARC.f;
      if (ARC.cam && ARC.cam !== camera) return;          // hanya kamera utama
      if (!ARC.cam) {
        camera.updateMatrixWorld();
        ARC.cam = camera; ARC.scene = scene;
        // pandangan awal modul (sudah diatur agar seluruh adegan terlihat) -> dipakai mengukur diorama
        var vp = camera.projectionMatrix.clone().multiply(camera.matrixWorldInverse);
        ARC.saved = { p: camera.position.toArray(), q: camera.quaternion.toArray(), vp: vp.elements.slice() };
      }
      var tracking = f && f.tr === 1 && f.v && f.p;
      var anchored = tracking && f.a;
      if (!anchored) {
        scene.visible = false;
        arCtl(false);
        if (!tracking) arHint(true, 'Menyiapkan AR… gerakkan HP perlahan ke kiri-kanan', null, true);
        else if (f.rs === 2) arHint(true, 'Bidang datar ditemukan. Ketuk "Taruh di sini" atau arahkan ke tempat lain.', true, false);
        else if (f.r) arHint(true, 'Permukaan ini belum dipastikan datar… gerakkan HP perlahan di atasnya', false, false);
        else arHint(true, f.np > 0 ? 'Arahkan titik bidik ke lantai atau meja yang datar' : 'Arahkan kamera ke lantai/meja datar, gerakkan HP perlahan…', false, true);
        return;
      }
      // Jangkar baru (pertama kali / ketuk 2x): ukur adegan & hadapkan ke siswa
      if (f.aid !== ARC.aid || !ARC.G) {
        scene.visible = true;
        ARC.hidden.forEach(function(o) { o.visible = o.userData.__arWasVisible !== false; });
        var m = measureScene(scene, ARC.saved && ARC.saved.vp);
        if (!m) return;
        ARC.G = m.G; ARC.w = m.width; ARC.k = m.width / ARC.size; ARC.aid = f.aid; ARC.H = f.a.slice();
        ARC.hidden = m.hide;
        ARC.hidden.forEach(function(o) { o.userData.__arWasVisible = o.visible; o.visible = false; });
        ARC.psi = Math.atan2(f.v[12] - f.a[0], f.v[14] - f.a[2]);
      }
      ARC.H = f.a.slice();                                   // ARCore menyempurnakan posisi jangkar
      scene.visible = true;
      arHint(false);
      arCtl(true);
      var k = ARC.k, H = ARC.H, G = ARC.G, c = Math.cos(-ARC.psi), sN = Math.sin(-ARC.psi), v = f.v;
      // world -> adegan: p = G + k * Ry(-psi) (w - H)
      var dx = v[12] - H[0], dy = v[13] - H[1], dz = v[14] - H[2];
      camera.position.set(G[0] + k * (c * dx + sN * dz), G[1] + k * dy, G[2] + k * (-sN * dx + c * dz));
      // rotasi kamera: Ry(-psi) * Rw
      var Rw = [v[0], v[4], v[8], v[1], v[5], v[9], v[2], v[6], v[10]];
      var Ry = [c, 0, sN, 0, 1, 0, -sN, 0, c];
      var qq = matToQuat(mmul(Ry, Rw));
      camera.quaternion.set(qq[0], qq[1], qq[2], qq[3]);
      // proyeksi ARCore (meter) -> skala adegan (near/far dikali k)
      var P = f.p.slice(), N = 0.03 * k, F = 60 * k;
      P[10] = -(F + N) / (F - N); P[14] = -2 * F * N / (F - N);
      camera.projectionMatrix.fromArray(P);
      var Pi = inv4(P); if (Pi && camera.projectionMatrixInverse) camera.projectionMatrixInverse.fromArray(Pi);
    } catch (e) {}
  };
  // Siklus: aktif bila kamera AR menyala, tidak dalam mode QR, dan ARCore tersedia
  (function arcoreLoop() {
    try {
      var want = !!window.__arCameraActive && !(markerState.last && markerState.last.mode === 'qr') && arcoreSupported();
      if (want) {
        if (!ARC.on) { ARC.on = true; document.documentElement.setAttribute('data-arcore', '1'); }
        arcorePoll();
        arReticle(ARC.f);
      } else if (ARC.on) {
        ARC.on = false; document.documentElement.removeAttribute('data-arcore');
        arRestoreCamera(); arHint(false); arReticle(null); arCtl(false);
      }
    } catch (e) {}
    requestAnimationFrame(arcoreLoop);
  })();

  // --- 11. Riwayat Pengerjaan (offline) ---
  // Modul memanggil window.__arRecord({...}) setiap siswa memeriksa jawaban.
  // Data diteruskan ke aplikasi Android (AndroidBridge.recordProgress) dan
  // disimpan di perangkat. Tidak ada data yang dikirim ke server mana pun.
  window.__arRecord = function(rec) {
    try {
      rec = rec || {};
      if (!rec.module) rec.module = currentModuleId();
      rec.timestamp = Date.now();
      rec.mode = markerState.last
        ? (markerState.last.mode === 'qr' ? 'qr' : 'ar-besar')
        : (window.__arCameraActive ? 'kamera' : '3d');
      var json = JSON.stringify(rec);
      if (window.AndroidBridge && typeof window.AndroidBridge.recordProgress === 'function') {
        window.AndroidBridge.recordProgress(json);
        return true;
      }
      // Cadangan (mis. dibuka di peramban): simpan di penyimpanan lokal halaman
      var key = '__transformath_history';
      var list = [];
      try { list = JSON.parse(localStorage.getItem(key) || '[]'); } catch (e2) {}
      list.push(rec);
      localStorage.setItem(key, JSON.stringify(list.slice(-300)));
      return true;
    } catch (e) {
      return false;
    }
  };

  // --- 9. Install navigator.xr System ---
  var xrSystem = new SimpleEventTarget();
  xrSystem.isSessionSupported = function(mode) {
    if (mode === 'immersive-ar' || mode === 'inline') {
      return Promise.resolve(true);
    }
    return Promise.resolve(false);
  };
  xrSystem.requestSession = async function(mode, options) {
    if (window.__activeXRSession) {
      try { await window.__activeXRSession.end(); } catch (e) {}
    }
    await window.__openARCamera(true);
    var session = new PolyfillXRSession(mode, options);
    window.__activeXRSession = session;
    return session;
  };
  // offerSession sengaja TIDAK didefinisikan: @react-three/xr memanggil
  // offerSession() lalu membaca properti dari hasilnya; mengembalikan null
  // membuat modul Refleksi crash ("supportedFrameRates of null").

  try {
    Object.defineProperty(navigator, 'xr', {
      value: xrSystem,
      configurable: true,
      writable: true
    });
  } catch (e) {
    navigator.xr = xrSystem;
  }
})();
