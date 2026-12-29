// Logo et visuels de promotion : node scripts/generate_brand.js   (Playwright requis ; captures : lancer ScreenshotTest avant)
const { chromium } = require('playwright'); const fs = require('fs'), path = require('path');
const ROOT = path.resolve(__dirname, '..'), OUT = ROOT + '/store/marque/';
const b64 = f => fs.readFileSync(ROOT + '/' + f).toString('base64');
const FONT = process.env.FREDOKA || 'app/src/main/res/font/font_fredoka.ttf';
const shot = n => `data:image/png;base64,${b64(`app/build/screenshots/${n}.png`)}`;

// Visage rieur original, centré en 0,0, rayon 100
const face = `<circle r="100" fill="url(#f)"/><path d="M-58-12q17-30 34 0M24-12q17-30 34 0" fill="none" stroke="#4A2A12" stroke-width="13" stroke-linecap="round"/>
<path d="M-55 16H55A55 55 0 0 1-55 16Z" fill="#4A2A12" stroke="#4A2A12" stroke-width="8" stroke-linejoin="round"/><path d="M-31 55Q0 28 31 55Q0 80-31 55Z" fill="#FF5A5F"/>
<path d="M-50 18H50V24Q50 31 43 31H-43Q-50 31-50 24Z" fill="#fff"/>`;
const defs = `<defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#FFB000"/><stop offset="1" stop-color="#FF5C1A"/></linearGradient>
<linearGradient id="f" x1="0" y1="0" x2="0" y2="1"><stop stop-color="#FFE45C"/><stop offset="1" stop-color="#FFC21A"/></linearGradient></defs>`;
// La touche en 512x512 : deux échos derrière le visage = la rafale
const mark = `<g><path d="M66 206h92M40 262h104M66 318h92" stroke="#fff" stroke-width="22" stroke-linecap="round" opacity=".95"/>
<g opacity=".38" transform="translate(212 262) scale(1.02)"><circle r="100" fill="#FFE45C"/></g><g opacity=".65" transform="translate(256 262) scale(1.16)"><circle r="100" fill="#FFE45C"/></g>
<g transform="translate(312 262) rotate(8) scale(1.38)">${face}</g></g>`;
const icon = (r = 116) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">${defs}<rect width="512" height="512" rx="${r}" fill="url(#bg)"/>${mark}</svg>`;
const f = s => `<svg class="f" viewBox="-102 -102 204 204" style="width:${s}px;height:${s}px">${defs}${face}</svg>`;
const burst = (sizes, gap = -14) => `<div class="burst">${sizes.map((s, i) => `<span style="margin-left:${i ? gap : 0}px;opacity:${1 - i * .1}">${f(s)}</span>`).join('')}</div>`;
const css = `@font-face{font-family:F;src:url(data:font/ttf;base64,${b64(FONT)});font-weight:300 700}
*{box-sizing:border-box;margin:0}body{font-family:F,sans-serif;font-weight:500;color:#2B1608}.f{display:block}.burst{display:flex;align-items:center}
.p{position:relative;overflow:hidden;background:linear-gradient(140deg,#FFB000,#FF5C1A)}.dark{background:linear-gradient(150deg,#1B1230,#43207A);color:#fff}
h1{font-weight:700;line-height:1.02;letter-spacing:-.02em}.kb{display:block;border-radius:36px;box-shadow:0 30px 70px #0005}.brand{display:flex;align-items:center;gap:20px;font-weight:700;font-size:54px}.brand svg{width:92px;border-radius:26px;box-shadow:0 0 0 5px #fff,0 8px 24px #0003}
.pill{display:inline-block;background:#2B1608;color:#fff;border-radius:99px;padding:22px 44px;font-size:40px;font-weight:600}.dark .pill{background:#FFB000;color:#2B1608}
.list div{display:flex;gap:28px;align-items:center;background:#ffffff1c;border-radius:32px;padding:26px 34px;font-size:42px}.list svg{width:60px;flex:none}`;
const brand = `<div class="brand">${icon()}Emojet</div>`;
const ic = d => `<svg viewBox="0 0 48 48" fill="none" stroke="#FFC21A" stroke-width="4.5" stroke-linecap="round" stroke-linejoin="round">${d}</svg>`;
const I = { burst: ic('<path d="M27 4 10 27h12l-3 17 19-25H26z"/>'), lock: ic('<rect x="9" y="21" width="30" height="22" rx="6"/><path d="M15 21v-6a9 9 0 0 1 18 0v6M24 30v5"/>'), brush: ic('<path d="M42 6 21 27M21 27c-7-3-13 2-12 9 0 4-3 6-5 6 12 4 24 0 21-11z"/>'), shield: ic('<path d="M24 4 41 10v12c0 11-7 18-17 22C14 40 7 33 7 22V10zM16 23l6 6 11-12"/>') };
const round = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">${defs}<circle cx="256" cy="256" r="256" fill="url(#bg)"/><g transform="translate(256 256) scale(.88) translate(-240 -262)">${mark}</g></svg>`;
const RES = '../../app/src/main/res/';   // icônes d'Android 7 et icône du Play Store
const legacy = Object.fromEntries(Object.entries({ mdpi: 48, hdpi: 72, xhdpi: 96, xxhdpi: 144, xxxhdpi: 192 }).flatMap(([d, px]) =>
  [[`${RES}mipmap-${d}/ic_launcher`, [px, px, icon(), 1]], [`${RES}mipmap-${d}/ic_launcher_round`, [px, px, round, 1]]]));
const P = {
  ...legacy, '../icon-512': [512, 512, icon(0)],
  'logo-icone-1024': [1024, 1024, icon(), 1],
  'logo-horizontal-fonce': [1600, 520, `<div style="display:flex;align-items:center;gap:56px;padding:40px;font-weight:700;font-size:300px;letter-spacing:-.03em;line-height:1"><div style="width:440px">${icon()}</div>Emojet</div>`, 1],
  'logo-horizontal-clair': [1600, 520, `<div style="display:flex;align-items:center;gap:56px;padding:40px;font-weight:700;font-size:300px;letter-spacing:-.03em;line-height:1;color:#fff"><div style="width:440px">${icon()}</div>Emojet</div>`, 1],
  'post-rafale-1080x1080': [1080, 1080, `<div class="p" style="height:100%;padding:64px">${brand}<h1 style="font-size:106px;margin-top:36px">Maintiens.<br>Ça part en rafale&nbsp;!</h1><div style="margin-top:36px">${burst([200, 176, 152, 128, 106, 86, 68])}</div><img class="kb" src="${shot('fr_emoji_burst_light')}" style="width:952px;margin-top:44px"></div>`],
  'post-secret-1080x1080': [1080, 1080, `<div class="p dark" style="height:100%;padding:64px">${brand}<h1 style="font-size:104px;margin-top:34px">Tes messages secrets, codés en emojis</h1><img class="kb" src="${shot('fr_secret')}" style="width:952px;margin-top:44px"></div>`],
  'story-testeurs-1080x1920': [1080, 1920, `<div class="p dark" style="height:100%;padding:150px 72px 0">${brand}<h1 style="font-size:138px;margin-top:64px">Je cherche des testeurs&nbsp;!</h1><p style="font-size:46px;margin-top:32px;opacity:.88;line-height:1.3">Un nouveau clavier Android, à essayer avant tout le monde.</p><div style="margin-top:44px">${burst([170, 150, 130, 110, 92, 76, 62])}</div>
<div class="list" style="display:grid;gap:20px;margin-top:52px"><div>${I.burst}Des emojis en rafale</div><div>${I.lock}Des messages secrets</div><div>${I.brush}Des mots géants en emojis</div><div>${I.shield}Zéro pub, zéro donnée collectée</div></div><div class="pill" style="margin-top:56px">Partant ? Écris-moi en privé</div></div>`],
  'story-rafale-1080x1920': [1080, 1920, `<div class="p" style="height:100%;padding:150px 72px 0">${brand}<h1 style="font-size:158px;margin-top:64px">Arrête de tapoter.<br>Maintiens.</h1><div style="margin-top:60px">${burst([220, 194, 168, 142, 116, 92, 70])}</div><img class="kb" src="${shot('fr_emoji_burst_light')}" style="width:936px;margin-top:84px"></div>`],
  'banniere-1200x630': [1200, 630, `<div class="p" style="height:100%;padding:56px 0 0 60px"><div style="width:560px">${brand}<h1 style="font-size:84px;margin-top:34px">Le clavier qui écrit tes emojis en rafale</h1><div style="margin-top:36px">${burst([116, 102, 88, 76, 64, 52])}</div></div><img class="kb" src="${shot('fr_emoji_burst_light')}" style="position:absolute;width:620px;left:660px;top:120px;transform:rotate(-4deg)"></div>`],
};
(async () => {
  fs.mkdirSync(OUT, { recursive: true }); fs.writeFileSync(OUT + 'logo-icone.svg', icon());
  const b = await chromium.launch(), pg = await b.newPage();
  for (const [n, [w, h, html, clear]] of Object.entries(P)) {
    await pg.setViewportSize({ width: w, height: h });
    await pg.setContent(`<style>${css}html,body{height:100%}body>svg{display:block;width:100%}</style>${html}`); await pg.evaluate(() => document.fonts.ready);
    const over = await pg.evaluate(() => [...document.querySelectorAll('h1,.pill,.list div,p,.burst,.brand')].filter(e => { const r = e.getBoundingClientRect(); return r.right > innerWidth || r.bottom > innerHeight || e.scrollWidth > e.clientWidth + 2; }).map(e => e.className || e.tagName));
    if (over.length) console.log('déborde', n, over);
    await pg.screenshot({ path: OUT + n + '.png', omitBackground: !!clear });
  }
  await b.close();
})();
