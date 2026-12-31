JSON.stringify({
  title: (document.querySelector('.doc-title') || {}).textContent,
  h1: [...document.querySelectorAll('h1')].map(e => e.textContent),
  h2: [...document.querySelectorAll('h2')].map(e => e.textContent),
  strong: [...document.querySelectorAll('strong')].map(e => e.textContent),
  em: [...document.querySelectorAll('em')].map(e => e.textContent),
  del: [...document.querySelectorAll('del,s')].map(e => e.textContent),
  tables: document.querySelectorAll('table').length,
  tableTools: document.querySelectorAll('.table-tools').length,
  katex: document.querySelectorAll('.katex').length,
  mathBlock: document.querySelectorAll('.math-block').length,
  codeBlocks: document.querySelectorAll('.code-block').length,
  hljsSpans: document.querySelectorAll('.code-block code span').length,
  codeLang: [...document.querySelectorAll('.code-lang')].map(e => e.textContent),
  editableCells: document.querySelectorAll('.editable-table [contenteditable=true]').length,
  ttBtns: [...document.querySelectorAll('.tt-btn')].map(e => e.textContent),
  cells: [...document.querySelectorAll('td,th')].map(e => e.textContent.trim())
})
