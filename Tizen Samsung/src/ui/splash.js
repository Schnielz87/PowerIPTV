// Startbild "Lichtsprung" mit Kinosaal-Streicher-Klang (Ton abschaltbar in den Einstellungen):
// Lichtstreifen rasen heran, Blitz, Logo und Schriftzug erscheinen, dann fliegt das Logo
// auf den Zuschauer zu, die Streifen rasen nach aussen weg und die Startseite kommt (gut 3,7 s).
// Jede Taste ueberspringt.
import { h } from '../util';
import { settings } from '../store';

const FLASH = 1.35, LEAVE = 2.85, OUT_END = 3.6, END = 3.75;
const COLORS = ['#ffd9a0', '#7ae0ff', '#2a7bff'];

export default function splash({ done }) {
  const canvas = document.createElement('canvas');
  canvas.className = 'warp';
  const logo = h('img', { src: 'assets/logo.png' });
  const name = h('div.name', null, h('span.power', null, 'Power'), h('span', null, 'IPTV'));
  const sub = h('div.sub', null, 'by Portiva', h('sup', null, '©'));
  const el = h('div.page.splash', null, canvas, h('div.mark', null, logo, name, sub));
  const timers = [];
  let raf = 0, audio = null, finished = false;
  const later = (fn, ms) => timers.push(setTimeout(fn, ms));
  const set = (node, opacity, transform, ms, ease) => {
    const e = ease || 'cubic-bezier(.2,.8,.2,1)';
    node.style.transition = `opacity ${ms}ms ${e}, transform ${ms}ms ${e}`;
    node.style.opacity = opacity;
    node.style.transform = transform;
  };
  const finish = () => {
    if (finished) return;
    finished = true;
    timers.forEach(clearTimeout);
    if (raf) cancelAnimationFrame(raf);
    done();
  };

  const stars = [];
  for (let i = 0; i < 300; i++) {
    const c = Math.random();
    stars.push({ a: Math.random() * 6.283, d: 0.15 + Math.random() * 1.2, h: c < 0.2 ? COLORS[0] : c < 0.6 ? COLORS[1] : COLORS[2] });
  }
  function draw(t) {
    const W = canvas.width, H = canvas.height, cx = W / 2, cy = H / 2, ctx = canvas.getContext('2d');
    ctx.globalAlpha = 1;
    ctx.fillStyle = 'rgba(6,11,22,.4)';
    ctx.fillRect(0, 0, W, H);
    const streak = (sp, out, alpha) => {
      for (let i = 0; i < stars.length; i++) {
        const s = stars[i];
        const d = out ? ((s.d * 0.6 + sp * 1.6) % 1.6) : (((s.d - sp * 1.4) % 1.4) + 1.4) % 1.4;
        const r1 = d * Math.max(W, H), r2 = r1 + (20 + sp * 260);
        ctx.strokeStyle = s.h;
        ctx.globalAlpha = Math.max(0, alpha * Math.min(1, d * 2));
        ctx.lineWidth = 1 + sp * 2;
        ctx.beginPath();
        ctx.moveTo(cx + Math.cos(s.a) * r1, cy + Math.sin(s.a) * r1);
        ctx.lineTo(cx + Math.cos(s.a) * r2, cy + Math.sin(s.a) * r2);
        ctx.stroke();
      }
      ctx.globalAlpha = 1;
    };
    if (t < FLASH) streak(Math.pow(t / FLASH, 2.4), false, 1);
    else if (t < LEAVE) {
      const k = Math.max(0, 1 - (t - FLASH) / 0.5);
      ctx.fillStyle = `rgba(255,255,255,${k})`;
      ctx.fillRect(0, 0, W, H);
      const g = ctx.createRadialGradient(cx, cy, 0, cx, cy, W * 0.45);
      g.addColorStop(0, 'rgba(122,224,255,.28)');
      g.addColorStop(1, 'rgba(0,0,0,0)');
      ctx.fillStyle = g;
      ctx.fillRect(0, 0, W, H);
    } else if (t < OUT_END) {
      const p = (t - LEAVE) / (OUT_END - LEAVE);
      streak(Math.pow(p, 0.7), true, 1 - p);
    }
  }

  return {
    el,
    onShow() {
      if (settings.introSound) {
        try {
          audio = new Audio('assets/intro.ogg');
          audio.volume = 0.85;
          const p = audio.play();
          if (p && p.catch) p.catch(() => {});
        } catch (e) { /* kein Ton */ }
      }
      canvas.width = el.clientWidth || 1920;
      canvas.height = el.clientHeight || 1080;
      [logo, name, sub].forEach((n) => { n.style.opacity = 0; });
      logo.style.transform = 'scale(.6)';
      later(() => set(logo, 1, 'scale(1.06)', 900), 1380);
      later(() => set(logo, 1, 'scale(1)', 700, 'ease-out'), 2150);
      later(() => set(name, 1, 'none', 600), 1750);
      later(() => set(sub, 1, 'none', 600), 2050);
      later(() => { set(name, 0, 'translateY(18px)', 260, 'ease-in'); set(sub, 0, 'translateY(18px)', 220, 'ease-in'); }, 2700);
      later(() => set(logo, 0, 'scale(7)', 650, 'cubic-bezier(.6,0,.9,.4)'), 2850);
      later(() => { el.style.transition = 'opacity 400ms ease'; el.style.opacity = 0; }, 3350);
      later(finish, END * 1000);
      const t0 = Date.now();
      const frame = () => {
        const t = (Date.now() - t0) / 1000;
        if (t < OUT_END + 0.1) { draw(t); raf = requestAnimationFrame(frame); } else raf = 0;
      };
      raf = requestAnimationFrame(frame);
    },
    onKey() { finish(); return true; },
  };
}
