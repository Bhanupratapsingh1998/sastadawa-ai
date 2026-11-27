// Generates realistic "phone photo of a handwritten prescription" test pages for SastaDawa AI.
// Fictional clinics, doctors and patients, for testing only. Run: node make.js, then render the HTML to PNG.
const fs = require('fs')
const path = require('path')

// Small seeded PRNG so every run produces the same images
function rng(seed) {
  let s = seed >>> 0
  return () => ((s = (s * 1664525 + 1013904223) >>> 0) / 4294967296)
}

const samples = [
  {
    file: 'rx1-fever-infection', seed: 11, font: 'Nothing You Could Do', size: 30, ink: '#1b2f8a',
    clinic: 'Sunrise Family Clinic', doctor: 'Dr. A. Mehta', deg: 'M.B.B.S., M.D. (Medicine)', reg: 'Regd. No. DEMO-1000',
    table: 'wood', tilt: -2.2,
    top: [['Ramesh Kumar  45/M', '26/11/26']],
    notes: ['c/o fever, sore throat x 3d', 'acidity ++', 'T - 100.4°F   BP - 130/84'],
    meds: [['Tab. Augmentin 625', '1 - 0 - 1  x 5d  (after food)'], ['Tab. Pan 40', '1 - 0 - 0  x 15d  (empty stomach)'], ['Tab. Dolo 650', 'SOS  (if fever > 100°F)']],
    advice: ['Warm saline gargles', 'Plenty of fluids'], review: 'Review after 5 days',
  },
  {
    file: 'rx2-diabetes-bp', seed: 23, font: 'Cedarville Cursive', size: 29, ink: '#111a3a',
    clinic: 'City Heart & Diabetes Centre', doctor: 'Dr. S. Iyer', deg: 'M.B.B.S., D.M. (Cardiology)', reg: 'Regd. No. DEMO-1001',
    table: 'grey', tilt: 1.8,
    top: [['Mrs. Sunita Sharma  58/F', '20/11/26']],
    notes: ['K/c/o T2DM, HTN', 'FBS - 168   PPBS - 242', 'BP - 150/94'],
    meds: [['Tab. Glycomet 500', '1 - 0 - 1  after meals  x 1 month'], ['Tab. Telma 40', '1 - 0 - 0  x 1 month'], ['Tab. Amlong 5', '0 - 0 - 1  x 1 month'], ['Tab. Atorva 10', '0 - 0 - 1  (HS)  x 1 month']],
    strike: 'Tab. Amlong 2.5',
    advice: ['Low salt, low sugar diet', 'Walk 30 min daily'], review: 'Review after 1 month with FBS, PPBS',
  },
  {
    file: 'rx3-thyroid-with-unmatched', seed: 37, font: 'Shadows Into Light', size: 33, ink: '#1e3a8a',
    clinic: 'Wellness Polyclinic', doctor: 'Dr. R. Verma', deg: 'M.B.B.S., D.N.B. (Family Med.)', reg: 'Regd. No. DEMO-1002',
    table: 'wood', tilt: 1.2,
    top: [['Priya Singh  34/F', '24/11/26']],
    notes: ['TSH - 8.2', 'burning micturition x 2d'],
    meds: [['Tab. Thyronorm 50 mcg', '1 - 0 - 0  empty stomach  x 30d'], ['Tab. Shelcal 500', '0 - 1 - 0  x 30d'], ['Tab. Zifi 200', '1 - 0 - 1  x 5d']],
    advice: ['Drink 3 L water / day'], review: 'Repeat TSH after 6 weeks',
  },
  {
    file: 'rx4-messy-handwriting', seed: 53, font: 'Dawning of a New Day', size: 36, ink: '#0b1020',
    clinic: 'Care Clinic', doctor: 'Dr. K. Nair', deg: 'M.B.B.S.', reg: 'Regd. No. DEMO-1003',
    table: 'grey', tilt: -3,
    top: [['Aman Gupta  29/M', '27/11/26']],
    notes: ['c/o cough, cold, bodyache', 'T - 101°F'],
    meds: [['Tab. Azithral 500', 'OD  x 3d'], ['Tab. Dolo 650', 'TDS  x 3d'], ['Tab. Pan 40', 'OD  before bkfst  x 5d']],
    advice: ['Steam inhalation BD'], review: 'SOS review',
  },
  {
    file: 'rx5-sustained-release', seed: 71, font: 'Kalam', size: 29, ink: '#1e2a78',
    clinic: 'Lifeline Diabetes Clinic', doctor: 'Dr. P. Rao', deg: 'M.B.B.S., M.D. (Endocrinology)', reg: 'Regd. No. DEMO-1004',
    table: 'wood', tilt: 1.4,
    top: [['Mr. Vikram Joshi  62/M', '25/11/26']],
    notes: ['K/c/o T2DM x 8 yrs, HTN', 'HbA1c - 8.1', 'BP - 142/90'],
    meds: [['Tab. Glycomet SR 500', '0 - 0 - 1  after dinner  x 1 month'], ['Tab. Telma 40', '1 - 0 - 0  x 1 month'], ['Tab. Atorva 10', '0 - 0 - 1  x 1 month']],
    advice: ['Do not crush SR tablet', 'Diet + walk daily'], review: 'Review after 1 month with HbA1c',
  },
]

for (const s of samples) {
  const r = rng(s.seed)
  const j = (amp) => ((r() - 0.5) * 2 * amp).toFixed(2)

  // Wraps every character in a span with its own small rotation, offset and size, like real handwriting
  const hand = (text, extra = {}) => {
    const size = extra.size ?? s.size
    const words = text.split(/(\s+)/).map((w) => {
      if (/^\s+$/.test(w)) return `<span style="display:inline-block;width:${(w.length * size * 0.22 + r() * 6).toFixed(1)}px"></span>`
      const chars = [...w].map((c) => {
        const op = (0.78 + r() * 0.22).toFixed(2)
        return `<span style="display:inline-block;transform:translateY(${j(1.6)}px) rotate(${j(4)}deg) scale(${(0.94 + r() * 0.12).toFixed(2)});opacity:${op};margin-right:${j(0.8)}px">${c === '<' ? '&lt;' : c === '>' ? '&gt;' : c}</span>`
      }).join('')
      return `<span style="display:inline-block;transform:rotate(${j(1.5)}deg)">${chars}</span>`
    }).join('')
    return `<div class="hw" style="font-size:${size}px;transform:rotate(${(extra.tilt ?? +j(1.4))}deg);margin-left:${(extra.indent ?? 0) + +j(10)}px;${extra.style ?? ''}">${words}</div>`
  }

  // A wobbly pen line (for underlines, braces, the signature)
  const wobble = (w, h, pts, stroke = 2.2) => {
    let d = ''
    for (let i = 0; i <= pts; i++) {
      const x = (w / pts) * i + +j(3)
      const y = h / 2 + +j(h / 2.2)
      d += (i === 0 ? 'M' : (i % 2 ? 'Q' : ' ')) + x.toFixed(1) + ' ' + y.toFixed(1) + ' '
    }
    if (pts % 2) d += `${w} ${h / 2}`
    return `<svg width="${w}" height="${h}" style="overflow:visible"><path d="${d}" fill="none" stroke="${s.ink}" stroke-width="${stroke}" stroke-linecap="round" filter="url(#rough)" opacity=".85"/></svg>`
  }

  const signature = () => {
    let d = `M 0 ${30 + +j(6)}`
    let x = 0
    for (let i = 0; i < 9; i++) {
      x += 14 + r() * 12
      d += ` C ${x - 10} ${(r() * 50).toFixed(1)}, ${x - 4} ${(10 + r() * 40).toFixed(1)}, ${x.toFixed(1)} ${(15 + r() * 25).toFixed(1)}`
    }
    d += ` M -6 ${44 + +j(4)} Q ${x / 2} ${36 + +j(8)} ${x + 20} ${40 + +j(6)}`
    return `<svg width="${x + 30}" height="60" style="overflow:visible"><path d="${d}" fill="none" stroke="${s.ink}" stroke-width="2.4" stroke-linecap="round" filter="url(#rough)"/></svg>`
  }

  const meds = s.meds.map(([m, d], i) => `
    <div class="med">
      ${hand(`${i + 1})  ${m}`, { size: s.size + 3, indent: 10 })}
      ${hand(d, { indent: 70, size: s.size - 2 })}
    </div>`).join('')

  const strike = s.strike ? `<div style="position:relative;display:inline-block;margin-left:40px;opacity:.85">${hand(s.strike, { size: s.size })}<div style="position:absolute;left:-6px;right:-10px;top:45%">${wobble(220, 10, 7, 2.6)}</div></div>` : ''

  const tables = {
    wood: 'radial-gradient(ellipse at 30% 20%, #8a6a4b 0%, #5d4330 55%, #3b2a1e 100%)',
    grey: 'radial-gradient(ellipse at 70% 30%, #9aa0a6 0%, #6b7177 60%, #44494e 100%)',
  }

  const html = `<!doctype html><html><head><meta charset="utf-8">
<link href="https://fonts.googleapis.com/css2?family=${s.font.replace(/ /g, '+')}&family=Libre+Baskerville:wght@400;700&family=Inter:wght@400;600&display=block" rel="stylesheet">
<style>
  html,body{margin:0;height:100%}
  body{background:${tables[s.table]};display:flex;align-items:center;justify-content:center;overflow:hidden;width:1000px;height:1300px}
  .wrap{transform:perspective(1600px) rotateX(5deg) rotateY(${j(3)}deg) rotate(${s.tilt}deg);filter:drop-shadow(0 18px 22px rgba(0,0,0,.45))}
  .page{width:800px;height:1130px;background:#fbf8f1;position:relative;overflow:hidden;padding:34px 46px;box-sizing:border-box}
  .page::before{content:"";position:absolute;inset:0;background:
      linear-gradient(${110 + +j(20)}deg, rgba(255,255,255,.0) 40%, rgba(255,255,255,.35) 55%, rgba(0,0,0,.0) 70%),
      linear-gradient(180deg, rgba(0,0,0,.0) 60%, rgba(60,40,20,.12) 100%),
      radial-gradient(ellipse at ${30 + r() * 40}% ${20 + r() * 30}%, rgba(0,0,0,0) 50%, rgba(50,35,20,.22) 100%);pointer-events:none;z-index:5}
  .page::after{content:"";position:absolute;left:0;right:0;top:${48 + +j(4)}%;height:2px;background:linear-gradient(90deg,rgba(0,0,0,.07),rgba(255,255,255,.6),rgba(0,0,0,.08));z-index:5}
  .grain{position:absolute;inset:0;z-index:6;opacity:.35;mix-blend-mode:multiply;pointer-events:none}
  .lh{border-bottom:2px solid #7a1f2b;padding-bottom:10px;display:flex;justify-content:space-between;align-items:flex-end;font-family:'Libre Baskerville',serif;color:#7a1f2b}
  .lh .c{font-size:27px;font-weight:700;letter-spacing:.5px}
  .lh .d{font-size:15px;color:#3b1d22;margin-top:4px}
  .lh .s{font:12px Inter;color:#5b4448;line-height:1.5}
  .hw{font-family:'${s.font}',cursive;color:${s.ink};line-height:1.15;filter:url(#ink);white-space:nowrap;transform-origin:left center}
  .med{margin:14px 0 6px}
  .rx{font-family:'${s.font}',cursive;color:${s.ink};font-size:64px;filter:url(#ink);transform:rotate(-8deg);display:inline-block;margin:6px 0 0 4px}
  .stamp{position:absolute;right:70px;bottom:150px;width:150px;height:150px;border:3px solid rgba(40,60,160,.55);border-radius:50%;transform:rotate(${-18 + +j(8)}deg);
     display:flex;align-items:center;justify-content:center;text-align:center;font:700 13px/1.3 Inter;color:rgba(40,60,160,.55);filter:url(#ink)}
  .stamp::before{content:"";position:absolute;inset:8px;border:1.5px solid rgba(40,60,160,.5);border-radius:50%}
  .foot{position:absolute;left:46px;right:46px;bottom:18px;border-top:1px solid #c9b8b0;padding-top:6px;font:10.5px Inter;color:#8a7a76;display:flex;justify-content:space-between}
</style></head><body>
<svg width="0" height="0" style="position:absolute">
  <filter id="ink"><feTurbulence type="fractalNoise" baseFrequency="0.9" numOctaves="2" seed="${s.seed}" result="n"/><feDisplacementMap in="SourceGraphic" in2="n" scale="1.6"/><feGaussianBlur stdDeviation="0.25"/></filter>
  <filter id="rough"><feTurbulence type="fractalNoise" baseFrequency="0.7" numOctaves="2" seed="${s.seed + 1}" result="n"/><feDisplacementMap in="SourceGraphic" in2="n" scale="2.2"/></filter>
  <filter id="paper"><feTurbulence type="fractalNoise" baseFrequency="0.85" numOctaves="3" seed="${s.seed + 2}"/><feColorMatrix values="0 0 0 0 .55  0 0 0 0 .5  0 0 0 0 .45  0 0 0 .55 0"/></filter>
</svg>
<div class="wrap"><div class="page">
  <svg class="grain" width="100%" height="100%"><rect width="100%" height="100%" filter="url(#paper)"/></svg>
  <div class="lh">
    <div><div class="c">${s.clinic}</div><div class="d">${s.doctor}, ${s.deg}</div><div class="s">${s.reg}</div></div>
    <div class="s" style="text-align:right">12, Sample Road, New Delhi<br>Timings: 10am–1pm, 5pm–8pm<br>Ph: 00000 00000</div>
  </div>

  <div style="display:flex;justify-content:space-between;margin-top:22px">
    ${hand(s.top[0][0], { size: s.size + 2, indent: 0 })}
    ${hand('Dt. ' + s.top[0][1], { size: s.size, indent: 0 })}
  </div>
  <div style="margin-top:10px">${s.notes.map((n) => hand(n, { indent: 6, size: s.size - 3 })).join('')}</div>

  <div class="rx">R<span style="font-size:.6em">x</span></div>
  ${meds}
  ${strike}

  <div style="margin-top:22px">${hand('Adv:', { size: s.size, indent: 0 })}${s.advice.map((a) => hand('- ' + a, { indent: 40, size: s.size - 3 })).join('')}</div>
  <div style="margin-top:12px">${hand(s.review, { size: s.size - 2, indent: 0 })}<div style="margin-left:6px">${wobble(260, 12, 9)}</div></div>

  <div class="stamp">${s.clinic.toUpperCase()}<br>DEMO ONLY</div>
  <div style="position:absolute;right:80px;bottom:60px;text-align:center">${signature()}<div style="font:12px Inter;color:#5b4448;margin-top:2px">(${s.doctor})</div></div>
  <div class="foot"><span>Not valid for sale of medicines · Sample for SastaDawa AI testing</span><span>Fictional doctor and patient</span></div>
</div></div>
</body></html>`
  fs.writeFileSync(path.join(__dirname, s.file + '.html'), html)
  console.log(s.file)
}
