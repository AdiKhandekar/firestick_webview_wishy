(() => {
  if (window.__streamySeek) return;
  function seek(delta) {
    if (delta === 'pauseAll') {
      for (const el of document.querySelectorAll('video,audio')) el.pause();
      for (const f of document.querySelectorAll('iframe'))
        f.contentWindow?.postMessage({streamySeekSeconds:delta}, '*');
      return;
    }
    if (![10,-10,30,-30,60,-60,'play','pause','toggle'].includes(delta)) return;
    const full = document.fullscreenElement;
    let best = null, score = 0;
    for (const el of document.querySelectorAll('video,iframe')) {
      const video = el.tagName === 'VIDEO';
      if (video && (!el.readyState || !Number.isFinite(el.currentTime))) continue;
      const r = el.getBoundingClientRect();
      const visible = Math.max(0, Math.min(innerWidth,r.right)-Math.max(0,r.left)) *
                      Math.max(0, Math.min(innerHeight,r.bottom)-Math.max(0,r.top));
      const active = full && (full === el || full.contains(el));
      if (!active && !visible && !(video && !el.paused)) continue;
      const rank = visible + (active ? 1e10 : 0) + (video && !el.paused ? 1e8 : 0);
      if (rank > score) { best = el; score = rank; }
    }
    if (!best) return;
    if (best.tagName === 'IFRAME') {
      best.contentWindow?.postMessage({streamySeekSeconds:delta}, '*');
      return;
    }
    if (typeof delta === 'string') {
      if (delta === 'pause' || (delta === 'toggle' && !best.paused)) best.pause();
      else best.play().catch(() => {});
      return;
    }
    let start = 0, end = best.duration;
    const ranges = best.seekable;
    for (let i=0; i<ranges.length; i++) {
      if (best.currentTime >= ranges.start(i) && best.currentTime <= ranges.end(i)) {
        start = ranges.start(i); end = ranges.end(i); break;
      }
    }
    if (Number.isFinite(end) && end > start)
      best.currentTime = Math.min(end, Math.max(start, best.currentTime + delta));
  }
  window.__streamySeek = seek;
  if (window !== window.top) window.addEventListener('message', e => {
    if (e.source === window.parent) seek(e.data?.streamySeekSeconds);
  });
})();