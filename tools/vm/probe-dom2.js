JSON.stringify({
  rows: [...document.querySelectorAll('table tr')].map(r => [...r.children].map(c => c.textContent.trim().slice(0, 30))),
  toolsNextSibling: (() => { const t = document.querySelector('.table-tools'); const n = t && t.nextElementSibling; return n ? n.tagName + '.' + n.className : null; })(),
  bodyBlocks: [...document.getElementById('content').children].map(e => e.tagName + (e.className ? '.' + e.className : '')).slice(0, 20),
  viewport: { w: window.innerWidth, h: window.innerHeight, dpr: window.devicePixelRatio }
})
