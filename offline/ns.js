/* OFFLINE copy: browser storage ko live app se alag rakhna + bina internet ke chalana (service worker) */
(function () {
    var P = 'bjoff_';
    try {
        var S = Storage.prototype, g = S.getItem, s = S.setItem, r = S.removeItem;
        S.getItem = function (k) { return g.call(this, P + k); };
        S.setItem = function (k, v) { return s.call(this, P + k, v); };
        S.removeItem = function (k) { return r.call(this, P + k); };
    } catch (e) {}
    if ('serviceWorker' in navigator && !/BhartiJewellersApp/.test(navigator.userAgent) && (location.protocol === 'https:' || location.hostname === 'localhost')) {
        window.addEventListener('load', function () { navigator.serviceWorker.register('sw.js').catch(function () {}); });
    }
})();
