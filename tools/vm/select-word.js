(function () {
  var p = [...document.querySelectorAll('p')].find(x => x.textContent.indexOf('加粗') >= 0 && x.textContent.indexOf('斜体') >= 0);
  if (!p) return 'no paragraph';
  var walker = document.createTreeWalker(p, NodeFilter.SHOW_TEXT);
  var node;
  while ((node = walker.nextNode())) {
    var i = node.nodeValue.indexOf('和');
    if (i >= 0) {
      var r = document.createRange();
      r.setStart(node, i);
      r.setEnd(node, i + 1);
      var s = window.getSelection();
      s.removeAllRanges();
      s.addRange(r);
      return 'selected:' + s.toString();
    }
  }
  return 'not found';
})()
