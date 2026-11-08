const { chromium, devices } = require('playwright');
// PHONE=1 -> profil HP Android (UA Android, layar sentuh, DPR asli)
const PAGE = process.env.PHONE ? devices['Pixel 7'] : {viewport:{width:390,height:844}};
const F=require('path').resolve(__dirname,'../../app/src/main/assets/public/fonts/unicode-font-resolver')+'/';
(async () => {
  const b = await chromium.launch({args:['--use-gl=swiftshader','--enable-unsafe-swiftshader']});
  for (const m of process.argv.slice(2)) {
    const errs=[];
    const p = await b.newPage(PAGE);
    await p.route(/^https?:\/\/(?!localhost)/, r=>{const u=r.request().url(); if(u.includes('unicode-font-resolver')){const rel=u.replace(/^.*packages\/data\//,''); return require('fs').existsSync(F+rel)?r.fulfill({path:F+rel,headers:{'access-control-allow-origin':'*'}}):r.abort();} errs.push('EXT '+u.slice(0,60)); r.abort();});
    p.on('pageerror', e=>errs.push('ERR '+e.message.slice(0,120)));
    await p.goto(`http://localhost:8765/public/${m}/index.html`,{waitUntil:'load'}); await p.waitForTimeout(6000);
    if (m==='dilatasi') { await p.getByRole('button',{name:/mengerti/i}).click({force:true}).catch(()=>{}); await p.waitForTimeout(800); }
    const res = await p.evaluate(async()=>{
      const sleep=t=>new Promise(r=>setTimeout(r,t));
      const ev=(a,b2)=>window.dispatchEvent(new DeviceOrientationEvent('deviceorientation',{alpha:a,beta:b2,gamma:0}));
      const cv=()=>[...document.querySelectorAll('canvas')].sort((a,b)=>b.offsetWidth*b.offsetHeight-a.offsetWidth*a.offsetHeight)[0];
      const pt=(x,y)=>{const M=new DOMMatrix(getComputedStyle(cv()).transform);const q=M.transformPoint(new DOMPoint(x,y));return [Math.round(q.x/q.w),Math.round(q.y/q.w)]};
      const settle=async(a,b2)=>{for(let i=0;i<25;i++){ev(a,b2);await sleep(20);}};
      const out={};
      // 1) AR Kamera + giroskop
      await settle(0,60); window.__openARCamera(true); await sleep(300); await settle(0,60);
      const c0=pt(195,422); await settle(15,60); const c1=pt(195,422); await settle(0,60);
      out.camGyro = c1[0]-c0[0] > 40;
      // 2) titik lantai (ketuk 2x di canvas)
      const c=cv(); const fire=(type,x,y)=>c.dispatchEvent(new PointerEvent(type,{clientX:x,clientY:y,bubbles:true}));
      const before=pt(195,422);
      fire('pointerup',120,560); fire('pointerup',120,560); await sleep(1500);
      const after=pt(195,422);
      out.floorTap = (after[0]-before[0]) < -20;     // objek pindah ke kiri (ke titik ketukan)
      await settle(15,60); const f1=pt(195,422); await settle(0,60);
      out.floorGyro = f1[0]-after[0] > 40;            // tetap menempel setelah dipindah
      window.__closeARCamera(); await sleep(500);
      out.camOffClean = !getComputedStyle(cv()).transform.includes('matrix3d');
      return out;
    });
    console.log(m.padEnd(10), JSON.stringify(res), errs.length?errs.slice(0,3).join(' | '):'no-errors');
    await p.close();
    // 3) mode QR & AR Besar
    const q = await b.newPage(PAGE); const e2=[];
    await q.route(/^https?:\/\/(?!localhost)/, r=>{const u=r.request().url(); if(u.includes('unicode-font-resolver')){const rel=u.replace(/^.*packages\/data\//,''); return require('fs').existsSync(F+rel)?r.fulfill({path:F+rel,headers:{'access-control-allow-origin':'*'}}):r.abort();} r.abort();});
    q.on('pageerror', e=>e2.push('ERR '+e.message.slice(0,120)));
    await q.goto(`http://localhost:8765/public/${m}/index.html?marker=1`,{waitUntil:'load'}); await q.waitForTimeout(6000);
    const r2 = await q.evaluate(async()=>{
      const sleep=t=>new Promise(r=>setTimeout(r,t));
      const cv=()=>[...document.querySelectorAll('canvas')].sort((a,b)=>b.offsetWidth*b.offsetHeight-a.offsetWidth*a.offsetHeight)[0];
      const ev=(a,b2)=>window.dispatchEvent(new DeviceOrientationEvent('deviceorientation',{alpha:a,beta:b2,gamma:0}));
      for(let i=0;i<10;i++){ev(0,60);await sleep(20);}
      window.__arSetMarker(.3,.4,.3,'qr'); await sleep(2500);
      const tq=getComputedStyle(cv()).transform; const M=new DOMMatrix(tq); const pq=M.transformPoint(new DOMPoint(195,422));
      for(let i=0;i<10;i++){ev(20,60);await sleep(20);}
      const tq2=getComputedStyle(cv()).transform;
      window.__arSetMarker(.5,.5,.4,'full'); await sleep(600);
      for(let i=0;i<10;i++){ev(0,60);await sleep(20);}
      const tf=getComputedStyle(cv()).transform;
      return {qrMovesToQR: pq.x/pq.w < 195, qrIgnoresGyro: tq===tq2, fullHasGyro: tf.includes('matrix3d')};
    });
    console.log(' '.repeat(10), JSON.stringify(r2), e2.length?e2.slice(0,3).join(' | '):'no-errors');
    await q.close();
  }
  await b.close();
})();
