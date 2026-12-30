(function () {
  var ENDPOINT = 'https://ris.labnexa.in/api/public/contact';
  var form = document.getElementById('lead');
  var err = document.getElementById('err');
  var picked = { product: '', casesPerMonth: '' };
  document.getElementById('yr').textContent = new Date().getFullYear();

  function pick(group, value) {
    picked[group] = value;
    document.querySelectorAll('[data-name="' + group + '"] .chip').forEach(function (c) {
      c.setAttribute('aria-pressed', c.dataset.value === value ? 'true' : 'false');
    });
  }
  document.querySelectorAll('.chips').forEach(function (g) {
    g.addEventListener('click', function (e) {
      var c = e.target.closest('.chip'); if (c) pick(g.dataset.name, c.dataset.value);
    });
  });
  // Coming from a product page (/?product=RIS#contact): choose it for the visitor
  var want = new URLSearchParams(location.search).get('product');
  if (want === 'LIMS' || want === 'RIS' || want === 'BOTH') pick('product', want);
  // "Ask for a demo" buttons choose the product for the visitor
  document.querySelectorAll('a[data-product]').forEach(function (a) {
    a.addEventListener('click', function () { pick('product', a.dataset.product); });
  });

  function showErr(msg) { err.textContent = msg; err.hidden = false; }

  form.addEventListener('submit', function (e) {
    e.preventDefault();
    err.hidden = true;
    var f = new FormData(form);
    var v = function (k) { return (f.get(k) || '').toString().trim(); };
    if (!picked.product) return showErr('Choose LIMS, RIS or both.');
    if (!v('name') || !v('centerName')) return showErr('Enter your name and your centre or lab name.');
    if (!/^[+0-9 ()-]{8,20}$/.test(v('phone'))) return showErr('Enter a phone number we can call.');
    if (!picked.casesPerMonth) return showErr('Choose how many patients or cases you have in a month.');

    var btn = document.getElementById('submit');
    btn.disabled = true; btn.textContent = 'Sending…';
    fetch(ENDPOINT, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        product: picked.product, casesPerMonth: picked.casesPerMonth,
        name: v('name'), centerName: v('centerName'), phone: v('phone'),
        email: v('email') || null, city: v('city') || null, branches: v('branches'),
        message: v('message') || null, website: v('website'), source: 'labnexa.in'
      })
    }).then(function (r) {
      if (r.ok) {
        var phone = v('phone');
        var box = document.getElementById('formbox');
        box.innerHTML = '<div class="done" role="status"><h3>Thank you</h3><p></p></div>';
        box.querySelector('p').textContent = 'We will call you on ' + phone + ' soon to talk about your centre.';
        return;
      }
      return r.json().catch(function () { return {}; }).then(function (d) {
        showErr(d && d.message ? d.message : 'The message did not go through. Please try again.');
      });
    }).catch(function () {
      showErr('The message did not go through. Check your connection and try again.');
    }).finally(function () {
      if (document.body.contains(btn)) { btn.disabled = false; btn.textContent = 'Send'; }
    });
  });
})();
