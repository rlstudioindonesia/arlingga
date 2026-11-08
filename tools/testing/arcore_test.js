const { chromium, devices } = require('playwright');
// PHONE=1 -> profil HP Android (UA Android, layar sentuh, DPR asli)
const PAGE = process.env.PHONE ? devices['Pixel 7'] : {viewport:{width:390,height:844}};
const F=require('path').resolve(__dirname,'../../app/src/main/assets/public/fonts/unicode-font-resolver')+'/';
const OUT=(process.env.OUT||'/tmp/ar-shots')+'/'; require('fs').mkdirSync(OUT,{recursive:true});
(async () => {
  const b = await chromium.launch({args:['--use-gl=swiftshader','--enable-unsafe-swiftshader']});
  for (const m of process.argv.slice(2)) {
    const errs=[];
    const p = await b.newPage(PAGE);
    await p.addInitScript(()=>{
      window.__fake={tr:1,v:null,p:null,a:null,aid:0};
      const base={arcoreAvailable:()=>true, arcoreFrame:()=>JSON.stringify(window.__fake), arcoreRequestHit:(x,y)=>{window.__hit=[x,y]; const f=window.__fake; if(f.rs===2&&f.r){f.a=f.r.slice();f.aid++;delete f.r;f.rs=0;}}, arcoreResetAnchor:()=>{window.__fake.a=null}, hasAppControls:()=>true};
      window.AndroidBridge=new Proxy(base,{get:(t,k)=>k in t?t[k]:()=>{}});
      window.__pose=(th,R,h,A)=>{const c=[A[0]+R*Math.sin(th),A[1]+h,A[2]+R*Math.cos(th)];
        let f=[A[0]-c[0],A[1]-c[1],A[2]-c[2]];let n=Math.hypot(...f);f=f.map(x=>x/n);
        let x=[-f[2],0,f[0]];n=Math.hypot(...x);x=x.map(v=>v/n); // cross(f,up)
        const y=[x[1]*f[2]-x[2]*f[1],x[2]*f[0]-x[0]*f[2],x[0]*f[1]-x[1]*f[0]];
        return [x[0],x[1],x[2],0,y[0],y[1],y[2],0,-f[0],-f[1],-f[2],0,c[0],c[1],c[2],1];};
      const fov=60*Math.PI/180,asp=(innerWidth||390)/(innerHeight||844),t=1/Math.tan(fov/2),N=.05,Fr=50;
      window.__fake.p=[t/asp,0,0,0,0,t,0,0,0,0,-(Fr+N)/(Fr-N),-1,0,0,-2*Fr*N/(Fr-N),0];
    });
    await p.route(/^https?:\/\/(?!localhost)/, r=>{const u=r.request().url(); if(u.includes('unicode-font-resolver')){const rel=u.replace(/^.*packages\/data\//,''); return require('fs').existsSync(F+rel)?r.fulfill({path:F+rel,headers:{'access-control-allow-origin':'*'}}):r.abort();} r.abort();});
    p.on('pageerror', e=>errs.push('ERR '+e.message.slice(0,120)));
    await p.goto(`http://localhost:8765/public/${m}/index.html`,{waitUntil:'load'}); await p.waitForTimeout(7000);
    if (m==='dilatasi') { await p.getByRole('button',{name:/mengerti/i}).click({force:true}).catch(()=>{}); await p.waitForTimeout(800); }
    const A=[0.1,-1.2,-1.0];
    await p.evaluate(()=>{window.__openARCamera(true)}); 
    await p.evaluate(A=>{window.__fake.v=window.__pose(0,1.0,0.8,A)},A); await p.waitForTimeout(800);
    const hint=await p.evaluate(()=>{const e=document.getElementById('ar-core-hint');return {hint:!!e&&e.style.display!=='none', on:window.__arcoreActive()}});
    await p.screenshot({path:OUT+m+'_0search.png'});
    // Permukaan terdeteksi tetapi belum pasti datar: tombol "Taruh" nonaktif
    await p.evaluate(A=>{Object.assign(window.__fake,{r:A,rs:1,np:0})},A); await p.waitForTimeout(500);
    const unsure=await p.evaluate(()=>({btn:document.querySelector('.ar-core-place').disabled, ret:document.getElementById('ar-core-reticle').style.display!=='none'}));
    await p.screenshot({path:OUT+m+'_0unsure.png'});
    // Bidang datar: siswa menekan "Taruh di sini"
    await p.evaluate(()=>{Object.assign(window.__fake,{rs:2,np:1})}); await p.waitForTimeout(500);
    await p.screenshot({path:OUT+m+'_0flat.png'});
    const flat=await p.evaluate(()=>!document.querySelector('.ar-core-place').disabled);
    await p.evaluate(()=>document.querySelector('.ar-core-place').click()); await p.waitForTimeout(300);
    const placed=await p.evaluate(()=>!!window.__fake.a);
    console.log(m,'placement',JSON.stringify({unsure,flat,placed}));
    const shots=[[0,1.0,0.8],[0.9,1.0,0.8],[-0.9,1.0,0.8],[0,0.5,0.35]];
    for (const [i,s] of shots.entries()) { await p.evaluate(([s,A])=>{window.__fake.v=window.__pose(s[0],s[1],s[2],A)},[s,A]); await p.waitForTimeout(1500); await p.screenshot({path:OUT+m+'_'+(i+1)+'.png'}); }
    // Perbesar sampai ukuran manusia
    await p.evaluate(A=>{window.__fake.v=window.__pose(0,2.6,1.4,A)},A);
    for (let i=0;i<5;i++) await p.evaluate(()=>document.querySelector('#ar-core-ctl [data-k=up]').click());
    await p.waitForTimeout(1200); await p.screenshot({path:OUT+m+'_5big.png'});
    const size=await p.evaluate(()=>document.querySelector('#ar-core-ctl .ar-core-size').textContent);
    console.log(m,'size',size);
    const dbg=await p.evaluate(()=>window.__arcoreDebug());
    await p.evaluate(()=>window.__closeARCamera()); await p.waitForTimeout(1200);
    await p.screenshot({path:OUT+m+'_9off.png'});
    console.log(m, JSON.stringify(hint), JSON.stringify(dbg), errs.slice(0,3).join('|')||'no-errors');
    await p.close();
  }
  await b.close();
})();
