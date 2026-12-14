/* app 级共享态与页面路由：队列/播放状态一份，页面经 VinyllaApp 取，不重复存 */
(function () {
  var songs = [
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
  var queue = songs.slice(0, 6);
  var cur = -1, playing = false, position = 0, degraded = false;

  window.VinyllaApp = {
    queue: function () { return queue; },
    currentIndex: function () { return cur; },
    playerState: function () {
      var s = queue[cur] || {};
      return { title: s.title, artist: s.artist, duration: s.duration || 0, position: position,
               playing: playing, degraded: degraded, quality: degraded ? null : '标准 128k' };
    },
    playIndex: function (i, list) {
      if (list) queue = list.slice(0, 12);
      if (i < 0) i = queue.length - 1;
      if (i >= queue.length) i = 0;
      cur = i; playing = true; position = 0;
      var url = null; /* 真直链后接；先用 assets 兜底由壳处理 */
      if (window.Native && window.Native.play) window.Native.play(url || 'asset:///music/demo.mp3');
      else if (window.VinyllaAudio) window.VinyllaAudio.play(url);
      if (!location.pathname.endsWith('player.html')) location.href = 'player.html';
    },
    togglePlay: function () {
      playing = !playing;
      if (window.Native) { playing ? window.Native.play(window.VinyllaApp.currentUrl() || 'asset:///music/demo.mp3') : window.Native.pause(); }
    },
    currentUrl: function () { return null; },
    goSearch: function (kw) {
      if (window.Native && window.Native.api) {
        window.Native.api('/api/search', { kw: kw }).then(function (d) {
          var list = (d.data && d.data.songs) || d.data || [];
          if (list.length) window.VinyllaApp.playIndex(0, list);
        }).catch(function () {});
      } else {
        var hit = songs.filter(function (s) { return s.title.indexOf(kw) >= 0 || s.artist.indexOf(kw) >= 0; });
        window.VinyllaApp.playIndex(0, hit.length ? hit : songs);
      }
    }
  };

  /* 壳提供 position() 时把播放进度拉进来（轮询在 player.js 做） */
  if (window.Native && window.Native.position) {
    setInterval(function () {
      window.Native.position().then(function (ms) { position = Math.round((ms || 0) / 1000); });
    }, 500);
  }
})();
