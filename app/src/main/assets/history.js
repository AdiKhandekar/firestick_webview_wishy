(() => {
  if (window.__streamyHistory) return;
  window.__streamyHistory = true;
  const last = new WeakMap();
  function checkpoint(v, force, ended = false) {
    if (!(v instanceof HTMLVideoElement) || !Number.isFinite(v.duration) ||
        v.duration < 120 || v.duration > 86400 || v.videoWidth < 220 ||
        !Number.isFinite(v.currentTime) || v.currentTime < 60 || v.loop) return;
    const now = performance.now();
    if (!force && now - (last.get(v) ?? -20000) < 15000) return;
    last.set(v,now);
    console.info('StreamyWatch:' + (ended ? Math.round(v.duration) : Math.floor(v.currentTime)) + ':' + Math.round(v.duration));
  }
  document.addEventListener('timeupdate', e => checkpoint(e.target,false),true);
  for (const name of ['pause','ended','seeked'])
    document.addEventListener(name,e=>checkpoint(e.target,true,name === 'ended'),true);
  window.addEventListener('pagehide',()=>document.querySelectorAll('video').forEach(v=>checkpoint(v,true)));
})();