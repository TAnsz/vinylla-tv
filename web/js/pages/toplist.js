/* 榜单广场+详情（fixture 兜底，Native.api 优先） */
(function () {
  var boards = [
    { id: 'tx_hot', name: '热歌榜' },
    { id: 'tx_new', name: '新歌榜' },
    { id: 'tx_rise', name: '飙升榜' },
    { id: 'kw_love', name: '情歌榜' },
    { id: 'kw_classic', name: '经典榜' }
  ];
  var elB = document.getElementById('boards'), elS = document.getElementById('songs'), elT = document.getElementById('board-title');
  var cur = 0;

  function fmt(s) { return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); }

  function renderBoards() {
    elB.innerHTML = '';
    boards.forEach(function (b, i) {
      var row = document.createElement('div');
      row.className = 'glass-l1';
      row.setAttribute('data-focusable', ''); row.setAttribute('tabindex', '-1');
      row.style.cssText = 'height:40px;border-radius:12px;display:flex;align-items:center;padding:0 14px;gap:8px;';
      row.innerHTML = '<span class="t-body" style="font-weight:600;flex:1">' + b.name + '</span>' +
        '<span class="t-caption t-2 num">' + (i === cur ? '●' : '') + '</span>';
      row.onclick = function () { pick(i); };
      elB.appendChild(row);
    });
  }

  function renderSongs(list) {
    elS.innerHTML = '';
    list.slice(0, 12).forEach(function (s, i) {
      var row = document.createElement('div');
      row.className = 'glass-l1';
      row.setAttribute('data-focusable', ''); row.setAttribute('tabindex', '-1');
      row.style.cssText = 'height:42px;border-radius:12px;display:flex;align-items:center;gap:14px;padding:0 16px;';
      row.innerHTML = '<span class="num" style="font-weight:700;width:24px;color:' + (i < 3 ? 'var(--primary)' : 'var(--ink-2)') + '">' + String(i + 1).padStart(2, '0') + '</span>' +
        '<span class="t-body" style="flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">' + s.title + '</span>' +
        '<span class="t-caption t-2">' + s.artist + '</span>' +
        '<span class="t-caption t-2 num">' + fmt(s.duration) + '</span>';
      row.onclick = function () { if (window.VinyllaApp) window.VinyllaApp.playIndex(i, list); };
      elS.appendChild(row);
    });
    if (window.VinyllaNav) window.VinyllaNav.setItems('toplist:songs', list.slice(0, 12).map(function (_, i) { return 'toplist:songs:' + i; }));
  }

  function pick(i) {
    cur = i;
    elT.textContent = boards[cur].name;
    renderBoards();
    if (window.Native && window.Native.api) {
      window.Native.api('/api/toplist', { board: boards[cur].id, size: 12 })
        .then(function (d) { renderSongs(d.data || d); })
        .catch(function () { renderSongs(fixSongs()); });
    } else renderSongs(fixSongs());
  }

  function fixSongs() {
    return [
      { id: '1', title: '晴天', artist: '周杰伦', duration: 269 },
      { id: '2', title: '七里香', artist: '周杰伦', duration: 296 },
      { id: '3', title: '童话镇', artist: '陈一发儿', duration: 245 },
      { id: '4', title: '消愁', artist: '毛不易', duration: 257 },
      { id: '5', title: '平凡之路', artist: '朴树', duration: 308 },
      { id: '6', title: '海阔天空', artist: 'Beyond', duration: 326 },
      { id: '7', title: '告白气球', artist: '周杰伦', duration: 215 },
      { id: '8', title: '突然好想你', artist: '五月天', duration: 236 },
      { id: '9', title: '光年之外', artist: '邓紫棋', duration: 246 },
      { id: '10', title: '倔强', artist: '五月天', duration: 259 },
      { id: '11', title: '温柔', artist: '五月天', duration: 267 },
      { id: '12', title: '她说', artist: '林俊杰', duration: 269 }
    ];
  }

  renderBoards(); pick(0);

  if (window.VinyllaNav) {
    window.VinyllaNav.defineArea('toplist:boards', { axis: 'y', itemCount: boards.length, exitKeys: { right: 'toplist:songs' } });
    window.VinyllaNav.defineArea('toplist:songs', { axis: 'y', itemCount: 12, exitKeys: { left: 'toplist:boards' } });
    window.VinyllaNav.setItems('toplist:boards', boards.map(function (_, i) { return 'toplist:boards:' + i; }));
  }
})();
