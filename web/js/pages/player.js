/* 播放页：封面/进度/四按钮；数据与播放由 VinyllaApp 统一管 */
(function () {
  var els = {
    title: document.getElementById('title'), artist: document.getElementById('artist'),
    bar: document.getElementById('bar'), cur: document.getElementById('t-cur'), dur: document.getElementById('t-dur'),
    g: document.getElementById('g-toggle'), l: document.getElementById('l-toggle'),
    quality: document.getElementById('quality-tag'), cover: document.getElementById('cover')
  };

  function fmt(s) { s = Math.max(0, s | 0); return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); }
  function render(st) {
    if (!st) return;
    els.title.textContent = st.title || '—';
    els.artist.textContent = st.artist || '—';
    els.dur.textContent = fmt(st.duration || 0);
    els.bar.style.width = (st.duration ? Math.min(100, 100 * (st.position || 0) / st.duration) : 0) + '%';
    els.cur.textContent = fmt(st.position || 0);
    els.g.textContent = st.playing ? '⏸' : '▶';
    els.l.textContent = st.playing ? '暂停' : '播放';
    if (st.degraded) { els.quality.textContent = '实际 128k'; els.quality.style.color = 'var(--warn)'; }
    else if (st.quality) { els.quality.textContent = st.quality; }
  }

  /* 轮询状态（壳没提供事件就 500ms 问一次） */
  function tick() {
    if (window.VinyllaApp && window.VinyllaApp.playerState) {
      render(window.VinyllaApp.playerState());
    }
    setTimeout(tick, 500);
  }
  tick();

  document.querySelectorAll('[data-act]').forEach(function (btn) {
    btn.onclick = function () {
      var act = btn.dataset.act;
      if (!window.VinyllaApp) return;
      if (act === 'toggle') window.VinyllaApp.togglePlay();
      if (act === 'prev') window.VinyllaApp.playIndex(window.VinyllaApp.currentIndex() - 1);
      if (act === 'next') window.VinyllaApp.playIndex(window.VinyllaApp.currentIndex() + 1);
      if (act === 'back') history.back();
    };
  });

  if (window.VinyllaNav) {
    window.VinyllaNav.defineArea('player:ctl', { axis: 'x', itemCount: 4, exitKeys: {} });
    window.VinyllaNav.setItems('player:ctl', ['player:ctl:0', 'player:ctl:1', 'player:ctl:2', 'player:ctl:3']);
    window.VinyllaNav.focus('player:ctl:1');
  }
})();
