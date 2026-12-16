const menu = document.querySelector('#menu');
menu.addEventListener('click', () => {
  menu.setAttribute('aria-expanded', document.querySelector('#links').classList.toggle('open'));
});
for (const link of document.querySelectorAll('aside a,nav a')) {
  if (link.pathname === location.pathname && !link.hash) link.setAttribute('aria-current','page');
}
document.addEventListener('submit', event => event.target.setAttribute('aria-busy','true'));
window.addEventListener('pageshow', () => document.querySelectorAll('form').forEach(f=>f.removeAttribute('aria-busy')));

for (const input of document.querySelectorAll('input[name="isbn"]')) {
  const validate = () => {
    const raw = input.value.trim();
    const digits = raw.replace(/[ -]/g, '');
    const valid = /^[0-9]{13}$/.test(digits) &&
      [...digits].reduce((sum, d, i) => sum + Number(d) * (i % 2 ? 3 : 1), 0) % 10 === 0;
    input.setCustomValidity(!raw || valid ? '' :
      'Check the 13 ISBN digits, or clear this field to get an automatic book code.');
  };
  input.addEventListener('input', validate);
  window.addEventListener('pageshow', validate);
  validate();
}
