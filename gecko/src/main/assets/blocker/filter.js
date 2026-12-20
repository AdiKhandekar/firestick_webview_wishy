const hosts = fetch(browser.runtime.getURL("blocklist.txt"))
  .then(r => { if (!r.ok) throw Error("Missing blocklist"); return r.text(); })
  .then(text => new Set(text.trim().split(/\s+/)));
browser.webRequest.onBeforeRequest.addListener(async req => {
  try {
    const rules = await hosts;
    if (!rules.size) return {cancel:true};
    let host = new URL(req.url).hostname;
    while (host) {
      if (rules.has(host)) return {cancel:true};
      if (!host.includes(".")) break;
      host = host.substring(host.indexOf(".")+1);
    }
    return {};
  } catch (_) { return {cancel:true}; }
}, {urls:["http://*/*","https://*/*"]}, ["blocking"]);
