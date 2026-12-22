(function () {
  if (window !== window.top || document.getElementById('streamy-chat-filter')) return;
  // Match the dedicated chat slot, never a layout containing the player.
  const frame = 'iframe[title="Live Chat"][src^="https://bantertalks.com/c/"]';
  const style = document.createElement('style');
  style.id = 'streamy-chat-filter';
  style.textContent = frame + '{display:none!important}' +
    'div.shrink-0:has(> ' + frame + ':only-child){display:none!important}';
  function attach() {
    if (!document.documentElement) return false;
    (document.head || document.documentElement).appendChild(style);
    return true;
  }
  if (!attach()) {
    const observer = new MutationObserver(() => { if (attach()) observer.disconnect(); });
    observer.observe(document, {childList:true});
  }
})();