(() => {
  if (window.__streamySeek) return;
  let frozen, child, range;
  window.__streamyRange = () => range;
  function report(values) {
    range = values;
    if (window !== window.top) window.parent.postMessage({streamyRange:values}, '*');
  }
  window.addEventListener('message', e => {
    const values = e.data?.streamyRange;
    if (child && e.source === child && Array.isArray(values) && values.length === 3 &&
        values.every(Number.isFinite)) report(values);
  });
  function finish(offset, resume) {
    const v = frozen;
    frozen = null;
    if (child) child.postMessage({streamySeekSeconds:resume ? offset : 'discard'}, '*');
    child = null;
    range = null;
    if (!v || v.el.currentSrc !== v.src) return;
    try {
      if (typeof offset === 'number')
        v.el.currentTime = Math.max(v.start, Math.min(v.end, v.time + offset));
    } finally {
      if (resume && v.playing) v.el.play().catch(() => {});
    }
  }
  function seek(delta) {
    if (delta === 'cancel' || delta === 'discard') {
      finish(delta, delta === 'cancel');
      return;
    }
    if (typeof delta === 'object' && Number.isFinite(delta?.commit)) {
      if (child) {
        child.postMessage({streamySeekSeconds:{commit:delta.commit}}, '*');
        child = null; range = null;
      } else finish(delta.commit, true);
      return;
    }
    if (delta === 'pauseAll') {
      frozen = child = range = null;
      for (const el of document.querySelectorAll('video,audio')) el.pause();
      for (const f of document.querySelectorAll('iframe'))
        f.contentWindow?.postMessage({streamySeekSeconds:delta}, '*');
      return;
    }
    const restoring = Number.isFinite(delta?.resume) && Number.isFinite(delta?.duration);
    if (!restoring && ![10,-10,'freeze','play','pause','toggle'].includes(delta)) return;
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
      if (delta === 'freeze') child = best.contentWindow;
      best.contentWindow?.postMessage({streamySeekSeconds:delta}, '*');
      return;
    }
    if (restoring) {
      if (Math.abs(best.duration - delta.duration) > 1 || !Number.isFinite(best.duration)) return;
      for (let i=0; i<best.seekable.length; i++) {
        if (delta.resume >= best.seekable.start(i) && delta.resume <= best.seekable.end(i)) {
          best.currentTime = delta.resume;
          console.info('StreamyRestored:' + delta.resume);
          break;
        }
      }
      return;
    }
    if (typeof delta === 'string' && delta !== 'freeze') {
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
    if (delta === 'freeze') {
      if (!Number.isFinite(end) || end <= start || frozen) return;
      frozen = {el:best, src:best.currentSrc, time:best.currentTime, playing:!best.paused, start, end};
      best.pause();
      report([start, frozen.time, end]);
      return;
    }
    if (Number.isFinite(end) && end > start)
      best.currentTime = Math.min(end, Math.max(start, best.currentTime + delta));
  }
  window.__streamySeek = seek;
  if (window !== window.top) window.addEventListener('message', e => {
    if (e.source === window.parent) seek(e.data?.streamySeekSeconds);
  });
})();