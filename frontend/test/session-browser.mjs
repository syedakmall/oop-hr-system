// Run with a disposable Stage 2 classes directory, the Java executable, and a Chromium browser executable.
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { access, mkdir, mkdtemp, readFile, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { createInterface } from 'node:readline';
import { fileURLToPath } from 'node:url';
import { setTimeout as delay } from 'node:timers/promises';
import { build, preview } from 'vite';
import { recordInteraction } from './record-interaction.mjs';
import { verifyAccountScreens } from './account-browser.mjs';

const [classes, java, browser, screenshots] = process.argv.slice(2);
const accountsOnly = screenshots === '--accounts';
const root = fileURLToPath(new URL('../', import.meta.url));
const work = await mkdtemp(path.join(tmpdir(), 'oophr-stage2-'));
const admin = randomUUID();
const staff = randomUUID();
const env = { ...process.env, HR_FIXTURE_ADMIN: admin, HR_FIXTURE_STAFF: staff };
for (const id of ['E002', 'E006', 'E008', 'E009']) env['HR_FIXTURE_' + id] = randomUUID();
delete env.GROQ_API_KEY;
assert.ok(!Object.hasOwn(env, 'GROQ_API_KEY'));
await assert.rejects(access(path.join(work, 'config.txt')), { code: 'ENOENT' });
const fixture = spawn(java, ['-Dgroq.endpoint=http://127.0.0.1:1', '-cp', classes, 'backend.SessionHttpTest', accountsOnly ? 'account-browser' : 'browser-fixture'],
  { cwd: work, env, windowsHide: true, stdio: ['pipe', 'pipe', 'inherit'] });
let edge, site, socket;

async function until(read, label) {
  for (let i = 0; i < 200; i++) {
    const value = await read();
    if (value) return value;
    await delay(100);
  }
  throw new Error('Timed out waiting for ' + label);
}

try {
  let apiPort, clockChanges = 0;
  const lines = createInterface({ input: fixture.stdout });
  lines.on('line', line => {
    if (line.startsWith('Browser fixture port ')) apiPort = Number(line.split(' ').at(-1));
    if (line.startsWith('PASS:')) console.log(line);
    if (line === 'Fixture clock advanced') clockChanges++;
  });
  await until(() => {
    if (fixture.exitCode !== null) throw new Error('Isolated backend failed');
    return apiPort;
  }, 'fictional backend');
  const outDir = path.join(work, 'website');
  await build({ root, envDir: false, logLevel: 'error', define: { 'import.meta.env.VITE_API_URL': '"/api"' }, build: { outDir } });
  site = await preview({ root, configFile: false, envDir: false, build: { outDir }, preview: {
    host: '127.0.0.1', port: 0, proxy: { '/api': 'http://127.0.0.1:' + apiPort },
  } });
  const origin = 'http://127.0.0.1:' + site.httpServer.address().port;
  const profile = path.join(work, 'browser');
  edge = spawn(browser, ['--headless=new', '--disable-background-networking', '--disable-extensions',
    '--no-first-run', '--remote-debugging-port=0', '--user-data-dir=' + profile, 'about:blank'],
    { windowsHide: true, stdio: 'ignore' });
  const devPort = await until(async () => {
    try { return (await readFile(path.join(profile, 'DevToolsActivePort'), 'utf8')).split(/\r?\n/)[0]; }
    catch { return null; }
  }, 'isolated browser');
  const tabs = await (await fetch('http://127.0.0.1:' + devPort + '/json/list')).json();
  socket = new WebSocket(tabs.find(tab => tab.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  let id = 0;
  const pending = new Map();
  socket.onmessage = event => {
    const msg = JSON.parse(event.data);
    if (pending.has(msg.id)) { pending.get(msg.id)(msg); pending.delete(msg.id); }
  };
  async function send(method, params = {}) {
    const seq = ++id;
    const reply = new Promise(resolve => pending.set(seq, resolve));
    socket.send(JSON.stringify({ id: seq, method, params }));
    const msg = await reply;
    if (msg.error) throw new Error(method + ' failed');
    return msg.result;
  }
  async function evaluate(expression) {
    const value = await send('Runtime.evaluate', { expression, returnByValue: true });
    if (value.exceptionDetails) throw new Error('Browser interaction failed');
    return value.result.value;
  }
  async function heading(label) {
    await until(() => evaluate("document.querySelector('h1')?.textContent === " + JSON.stringify(label)), label);
  }
  async function navigate(route) { await send('Page.navigate', { url: origin + route }); }
  async function signIn(name, password) {
    await heading('Sign in');
    for (const [field, value] of [['username', name], ['password', password]]) {
      await evaluate(`(() => { const el = document.getElementById(${JSON.stringify(field)});
        Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(el,${JSON.stringify(value)});
        el.dispatchEvent(new Event('input',{bubbles:true})); })()`);
    }
    await evaluate("document.querySelector('form').requestSubmit()");
  }
  async function reload(label) {
    await evaluate("document.querySelector('h1').textContent='Reloading'");
    await send('Page.reload', { ignoreCache: true });
    await heading(label);
  }
  async function logout() {
    await evaluate("[...document.querySelectorAll('button')].find(b => b.textContent.trim() === 'Log out').click()");
    await heading('Sign in');
  }

  async function key(name) {
    await send('Input.dispatchKeyEvent', { type: 'keyDown', key: name, code: name });
    await send('Input.dispatchKeyEvent', { type: 'keyUp', key: name, code: name });
  }
  async function point(index) {
    return evaluate(`(() => { const el = document.querySelectorAll('.chart-box circle')[${index}];
      const box = el.getBoundingClientRect(); return { x: box.x + box.width/2, y: box.y + box.height/2 }; })()`);
  }
  async function viewport(width, height) {
    await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: false });
  }
  async function click(selector) {
    await evaluate(`document.querySelector(${JSON.stringify(selector)}).click()`);
  }
  async function pageLink(route) {
    if (await evaluate("getComputedStyle(document.querySelector('.menu-btn')).display !== 'none' && !document.querySelector('.sidebar.is-open')")) {
      await click('.menu-btn');
    }
    await click(`nav a[href="${route}"]`);
  }
  async function capture(name) {
    if (!screenshots) return;
    // Capture the settled navigation highlight after React Router changes the active link.
    await send('Runtime.evaluate', { expression: 'Promise.all(document.getAnimations().map(a => a.finished.catch(() => {})))', awaitPromise: true });
    await mkdir(screenshots, { recursive: true });
    const { cssContentSize } = await send('Page.getLayoutMetrics');
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true,
      clip: { x: 0, y: 0, width: cssContentSize.width, height: cssContentSize.height, scale: 1 } });
    await writeFile(path.join(screenshots, name + '.png'), Buffer.from(data, 'base64'));
  }
  async function contains(text) {
    await until(() => evaluate(`document.body.innerText.includes(${JSON.stringify(text)})`), text);
  }
  // Keep the review offline, including the application's optional remote font stylesheet.
  await send('Network.enable');
  await send('Network.setBlockedURLs', { urls: ['https://*'] });
  await viewport(1440, 1000);
  if (accountsOnly) {
    await verifyAccountScreens({ evaluate, send, navigate, click, until, heading, contains, signIn, logout, viewport, pageLink,
      admin, existingPassword: env.HR_FIXTURE_E002,
      advance: async command => {
        const before = clockChanges;
        fixture.stdin.write(command + '\n');
        await until(() => clockChanges > before, 'test clock');
      },
    });
  } else await existingWorkflows();

  async function existingWorkflows() {
  await navigate('/employees');
  await heading('Sign in');
  await evaluate("sessionStorage.setItem('hr_logged_in','true')");
  await reload('Sign in');
  await signIn('office', admin);
  await heading('Dashboard');
  await navigate('/employees/E900');
  await contains('Test Intern');
  await evaluate("[...document.querySelectorAll('button')].find(b => b.textContent.trim() === 'Edit').click()");
  async function enterSalary(selector, amount) {
    await evaluate(`(() => {
      const el = document.querySelector(${JSON.stringify(selector)});
      Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(el, ${JSON.stringify(String(amount))});
      el.dispatchEvent(new Event('input', { bubbles: true }));
    })()`);
  }
  await enterSalary('#f-salary', 3010);
  assert.ok(await evaluate("document.querySelector('#f-salary').validity.rangeOverflow"));
  await enterSalary('#f-salary', 1017.25);
  await click('[aria-label="Increase by RM50"]');
  assert.equal(await evaluate("document.querySelector('#f-salary').value"), '1067.25');
  await click('[aria-label="Decrease by RM50"]');
  await click('[form="employee-form"]');
  await contains('Employee updated');
  await contains('1,017.25');
  await navigate('/promotions?employee=E004');
  await until(() => evaluate("document.querySelector('#p-salary')?.disabled === false"), 'eligible promotion');
  const promotionSalary = await evaluate("Number(document.querySelector('#p-salary').max) - 17.25");
  await enterSalary('#p-salary', promotionSalary);
  await click('[aria-labelledby="promote-h"] .btn--primary');
  await contains('Confirm promotion');
  await evaluate("[...document.querySelectorAll('button')].find(b => b.textContent.trim() === 'Confirm').click()");
  await contains('Promotion recorded');
  const saved = await send('Runtime.evaluate', { expression: "fetch('/api/employees/E004').then(r => r.json()).then(e => e.salary)",
    awaitPromise: true, returnByValue: true });
  assert.equal(saved.result.value, promotionSalary);
  console.log('PASS: employee edit and promotion accept manually entered salaries, including cents, and RM50 controls work');
  await navigate('/employees');
  await heading('Employees');
  await reload('Employees');
  const directory = (await send('Runtime.evaluate', {
    expression: "fetch('/api/employees?includeCounts=true').then(r => r.json()).then(({ active, total }) => ({ active, total }))",
    awaitPromise: true, returnByValue: true,
  })).result.value;
  const directoryHeading = `${directory.active} active of ${directory.total} total`;
  await contains(directoryHeading);
  await evaluate(`const search = document.querySelector('[type=search]');
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(search, 'E900');
    search.dispatchEvent(new Event('input', {bubbles:true}));`);
  await until(() => evaluate("document.querySelectorAll('tbody tr').length === 1 && document.querySelector('tbody').textContent.includes('E900')"), 'employee ID search');
  await evaluate("const statusFilter = document.querySelector('select[name=status]'); statusFilter.value = 'inactive'; statusFilter.dispatchEvent(new Event('change', {bubbles:true}))");
  await contains('No employees match');
  await contains(directoryHeading);
  await evaluate("statusFilter.value = 'all'; statusFilter.dispatchEvent(new Event('change', {bubbles:true}))");
  await contains('E900');
  await contains(directoryHeading);
  console.log('PASS: directory search and status filters preserve the full employee counts');
  await navigate('/reviews');
  await heading('Performance reviews');
  await contains('3.00/ 5');
  // Delay one preview so a newer draft can finish first.
  await evaluate(`const realFetch = window.fetch;
    window.fetch = (url, options) => {
      if (!String(url).endsWith('/reviews/preview')) return realFetch(url, options);
      window.fetch = realFetch;
      return new Promise(resolve => {
        window.finishOldPreview = () => resolve(new Response('{}', { status: 503 }));
      });
    };`);
  await click('[aria-labelledby="kpi-quality"] button:last-child');
  await until(() => evaluate("Boolean(window.finishOldPreview) && document.querySelector('.overall').ariaBusy === 'true'"), 'pending review preview');
  await click('[aria-labelledby="kpi-quality"] button:first-child');
  await contains('2.50/ 5');
  await evaluate('window.finishOldPreview()');
  await delay(100);
  assert.equal(await evaluate("document.querySelector('.overall-figure').textContent"), '2.50/ 5');
  await send('Network.setBlockedURLs', { urls: ['https://*', '*/api/reviews/preview'] });
  await click('[aria-labelledby="kpi-quality"] button:last-child');
  await contains('Preview unavailable.');
  assert.equal(await evaluate("document.querySelector('button[type=submit]').disabled"), false);
  await send('Network.setBlockedURLs', { urls: ['https://*'] });
  await click('.overall button');
  await contains('3.50/ 5');
  assert.ok(await evaluate("document.querySelector('.overall-figure').classList.contains('is-meets')"));
  await evaluate("const employee = document.querySelector('#r-emp'); employee.value = 'E900'; employee.dispatchEvent(new Event('change', {bubbles:true}))");
  await click('button[type=submit]');
  await contains('Review saved');
  console.log('PASS: review draft editing, loading, out-of-order response, failure, retry, highlight and save');
  await navigate('/leave');
  await heading('Leave');
  await contains('working day(s)');
  async function setLeaveDate(id, date) {
    await evaluate(`(() => { const input = document.getElementById(${JSON.stringify(id)});
      Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(input, ${JSON.stringify(date)});
      input.dispatchEvent(new Event('input', {bubbles:true})); })()`);
  }
  const year = new Date().getFullYear();
  await setLeaveDate('l-start', year + '-06-01');
  await setLeaveDate('l-end', year + '-06-07');
  await contains('5 working day(s)');
  await evaluate("const who = document.querySelector('#l-emp'); who.value = 'E900'; who.dispatchEvent(new Event('change', {bubbles:true}))");
  await contains('annual day(s) will remain');
  const projectedDays = await evaluate("document.querySelector('.tally + p').textContent.split(' ')[0]");
  // Hold a Medical preview, then let a newer Annual preview finish first.
  await evaluate(`const leaveFetch = window.fetch;
    window.fetch = (url, options) => {
      if (!String(url).endsWith('/leave/preview')) return leaveFetch(url, options);
      window.fetch = leaveFetch;
      return new Promise(resolve => { window.endOldLeave = () => resolve(new Response('{}', {status:503})); });
    };`);
  await click('#l-type + div button:nth-child(2)');
  await until(() => evaluate("Boolean(window.endOldLeave) && document.querySelector('.tally').ariaBusy === 'true'"), 'pending leave preview');
  await click('#l-type + div button:first-child');
  await contains('annual day(s) will remain');
  await evaluate('window.endOldLeave()');
  await delay(100);
  assert.ok(await evaluate("document.querySelector('.tally + p')?.textContent.includes('annual day(s) will remain')"));
  await send('Network.setBlockedURLs', { urls: ['https://*', '*/api/leave/preview'] });
  await click('#l-type + div button:last-child');
  await contains('Preview unavailable');
  await send('Network.setBlockedURLs', { urls: ['https://*'] });
  await click('.tally + div button');
  await contains('5 working day(s)');
  assert.ok(await evaluate("!document.body.textContent.includes('annual day(s) will remain')"));
  await click('#l-type + div button:first-child');
  await contains('annual day(s) will remain');
  await click('button[type=submit]');
  await contains('Leave recorded');
  await contains('These dates overlap');
  await until(async () => await evaluate("document.querySelector('.balance-figure--on')?.textContent") === projectedDays, 'saved leave balance');
  console.log('PASS: leave preview dates, draft changes, loading, retry, save and refreshed balance');
  await navigate('/progress?period=month');
  await heading('Progress');
  await click('.period-keys button:first-child');
  await until(() => evaluate("location.search.includes('period=week') && !document.querySelector('.is-refreshing')"), 'weekly progress');
  const weekly = (await send('Runtime.evaluate', {
    expression: "fetch('/api/progress?period=week').then(response => response.json())",
    awaitPromise: true, returnByValue: true,
  })).result.value;
  await contains(`${weekly.improvedCount} improved, ${weekly.declinedCount} declined`);
  const chartRows = await evaluate(`Array.from(document.querySelectorAll('.chart-table tbody'), body =>
    Array.from(body.rows, row => Array.from(row.cells).slice(1).map(cell => cell.textContent)))`);
  assert.deepEqual(chartRows[0], weekly.scoreTrend.map(point =>
    [point.average == null ? 'None' : point.average.toFixed(point.average % 1 ? 2 : 0)]));
  assert.deepEqual(chartRows[1], weekly.leaveTrend.map(point => [String(point.planned), String(point.unplanned)]));
  await evaluate("const sort = document.querySelector('#people-sort'); sort.value = 'name'; sort.dispatchEvent(new Event('change', {bubbles:true}))");
  const first = [...weekly.people].sort((a, b) => a.name.localeCompare(b.name))[0];
  const firstRow = '[aria-labelledby="people-h"] tbody tr:first-child';
  const cells = await evaluate(`Array.from(document.querySelector('${firstRow}').cells, cell => cell.textContent)`);
  assert.ok(cells[0].includes(first.name));
  assert.equal(cells[3], String(first.leaveDays));
  const leaveDelta = first.leaveDaysChange;
  assert.ok(cells[4].startsWith(leaveDelta === 0 ? 'No change' : (leaveDelta > 0 ? '+' : '−') + Math.abs(leaveDelta)));
  await click(firstRow);
  await until(async () => (await evaluate('location.pathname + location.search')) === `/employees/${first.id}?progress=week`, 'personal progress link');
  await contains('Review history');
  console.log('PASS: progress totals, both chart tables, period switch, sorting, leave change and employee navigation');
  await logout();
  await signIn('E002', env.HR_FIXTURE_E002);
  await heading('Welcome, Tan Wei Ming');
  await contains('Annual leave');
  assert.equal(await evaluate("document.querySelector('.employee-spark circle') !== null && document.querySelector('progress').max > 0"), true);
  assert.ok(await evaluate("document.querySelector('.sidebar-foot').getBoundingClientRect().bottom <= innerHeight"));
  await capture('overview-desktop');
  await navigate('/employees/E001');
  await heading('Welcome, Tan Wei Ming');
  assert.equal(await evaluate('location.pathname'), '/employee');

  await pageLink('/employee/performance');
  await heading('My Performance');
  await until(() => evaluate("document.querySelectorAll('.chart-box circle').length > 1"), 'personal chart');
  await evaluate('window.scrollTo(0,document.documentElement.scrollHeight)');
  await until(() => evaluate('scrollY > 0'), 'long-page scroll');
  assert.ok(await evaluate("document.querySelector('.sidebar').getBoundingClientRect().top === 0 && document.querySelector('.sidebar-foot').getBoundingClientRect().bottom <= innerHeight"));
  assert.ok(await evaluate("document.querySelector('.main').getBoundingClientRect().left >= document.querySelector('.sidebar').getBoundingClientRect().right"));
  await evaluate('window.scrollTo(0,0)');
  await until(() => evaluate('scrollY === 0'), 'scroll back to chart');
  await recordInteraction(send, screenshots && path.join(screenshots, 'chart-interaction.webm'), async () => {
    for (const i of [1, 3, 6]) {
      await send('Input.dispatchMouseEvent', { type: 'mouseMoved', ...await point(i) });
      await contains('Q');
      await delay(350);
      assert.ok(await evaluate("document.querySelector('.chart-box .dot--on') && /[0-9]{4}-Q[1-4]/.test(document.querySelector('.chart-tip-title').textContent)"));
    }
    await evaluate("document.querySelector('.chart-box svg').focus()");
    await key('End');
    await until(() => evaluate("document.querySelector('.chart-box svg').getAttribute('aria-valuenow') === '8'"), 'keyboard end');
    assert.equal(await evaluate("document.querySelector('.chart-tip-row strong').textContent"), '4.5');
    await key('ArrowLeft');
    await until(() => evaluate("document.querySelector('.chart-box svg').getAttribute('aria-valuenow') === '7'"), 'previous quarter');
    await delay(350);
  });
  await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: 15, y: 20 });
  await evaluate("document.querySelector('.chart-box svg').focus()");
  await key('Escape');
  await until(() => evaluate("!document.querySelector('.chart-tip')"), 'dismissed tooltip');
  await key('End');
  await capture('performance-desktop');
  await evaluate("const picker=document.querySelector('.employee-select select'); picker.value='quality'; picker.dispatchEvent(new Event('change',{bubbles:true}))");
  await until(() => evaluate("Boolean(document.querySelector('svg[aria-label*=quality]'))"), 'quality trend');
  await click('.chart-table summary');
  await contains('Period');
  await reload('My Performance');
  await pageLink('/employee/development');
  await heading('My Development');
  await contains('Not yet met');
  await contains('8 of 12 required months completed at G2');
  await contains('Next grade availability');
  assert.equal(await evaluate("getComputedStyle(document.querySelector('.current-step'),'::after').borderTopStyle"), 'dashed');
  await contains('G1 → G2');
  assert.equal(await evaluate("document.querySelector('.current-step strong').textContent"), 'G2');
  assert.equal(await evaluate("document.querySelector('.possible-step strong').textContent"), 'G3');
  assert.equal(await evaluate("/coaching/i.test(document.querySelector('main').innerText)"), false);
  await capture('development-desktop');

  await viewport(390, 844);
  await click('.menu-btn');
  await until(() => evaluate("document.querySelector('.menu-btn').getAttribute('aria-expanded') === 'true'"), 'open menu');
  await evaluate("document.querySelector('.menu-btn').focus()");
  await key('Escape');
  await until(() => evaluate("getComputedStyle(document.querySelector('.employee-drawer')).visibility === 'hidden'"), 'closed drawer');
  for (const [route, title] of [['/employee','Welcome, Tan Wei Ming'], ['/employee/performance','My Performance'], ['/employee/development','My Development']]) {
    await pageLink(route);
    await heading(title);
    assert.ok(await evaluate("document.querySelector('.employee-page').scrollWidth <= window.innerWidth"), 'Mobile content fits');
    if (route === '/employee') {
      assert.ok(await evaluate("document.querySelector('.employee-leave-history th:last-child').getBoundingClientRect().right <= document.documentElement.clientWidth"));
    }
    if (route.endsWith('performance')) {
      await until(() => evaluate("document.querySelectorAll('.chart-box circle').length > 3"), 'mobile data points');
      await evaluate("document.querySelector('.chart-box').scrollIntoView({block:'center'})");
      await send('Runtime.evaluate', {expression: 'Promise.all(document.getAnimations().map(a => a.finished.catch(() => {})))', awaitPromise: true});
      await send('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 1 });
      await send('Input.dispatchTouchEvent', {type: 'touchStart', touchPoints: [await point(3)]});
      await send('Input.dispatchTouchEvent', {type: 'touchEnd', touchPoints: []});
      await until(() => evaluate("Boolean(document.querySelector('.chart-tip'))"), 'touch tooltip');
      await send('Emulation.setTouchEmulationEnabled', { enabled: false });
      await evaluate('window.scrollTo(0,0)');
      assert.ok(await evaluate("document.querySelector('.chart-box svg').getBoundingClientRect().width <= window.innerWidth"));
    }
    await capture((route.split('/')[2] || 'overview') + '-mobile');
  }
  await send('Emulation.setEmulatedMedia', { features: [{name: 'prefers-reduced-motion', value: 'reduce'}] });
  await pageLink('/employee/performance');
  await heading('My Performance');
  await until(() => evaluate("Boolean(document.querySelector('.employee-chart-area'))"), 'reduced-motion chart render');
  assert.equal(await evaluate("getComputedStyle(document.querySelector('.employee-chart-area')).animationName"), 'none');
  assert.ok(await evaluate("parseFloat(getComputedStyle(document.querySelector('.employee-drawer')).transitionDuration) < 0.001"));
  await send('Emulation.setEmulatedMedia', { features: [] });
  await click('.menu-btn');
  await logout();
  await viewport(1440, 1000);

  await signIn('E006', env.HR_FIXTURE_E006);
  await contains('Contract');
  // Exercise loading, failure and retry without changing the backend or fixture records.
  await evaluate(`window.realFetch=window.fetch; window.fetch=(url,options)=>String(url).endsWith('/me/performance')
    ? new Promise(resolve=>{window.finishRead=()=>resolve(new Response('{}',{status:503}));})
    : window.realFetch(url,options)`);
  await pageLink('/employee/performance');
  await until(() => evaluate("Boolean(document.querySelector('[aria-busy=true]')) && Boolean(window.finishRead)"), 'loading');
  await evaluate('window.finishRead(); window.fetch=window.realFetch');
  await contains('This could not be loaded');
  await click('.state button');
  await heading('My Performance');
  await pageLink('/employee/development');
  await contains('At least 24 months of contract service');
  await logout();

  await signIn('E008', env.HR_FIXTURE_E008);
  await contains('Welcome,');
  await pageLink('/employee/development');
  await heading('My Development');
  assert.equal(await evaluate("document.querySelector('.current-step strong').textContent"), 'G5');
  assert.equal(await evaluate("document.querySelector('.possible-step')"), null);
  await logout();

  await signIn('E009', env.HR_FIXTURE_E009);
  await contains('No quarterly review has been recorded yet.');
  await contains('No leave recorded yet');
  await pageLink('/employee/performance');
  await contains('No quarterly reviews yet');
  assert.equal(await evaluate("document.querySelectorAll('.chart-box').length"), 0);
  await pageLink('/employee/development');
  await contains('Conversion to full-time');
  await contains('Full-time conversion');
  await contains('No promotions recorded yet');
  await send('Network.clearBrowserCookies');
  await pageLink('/employee');
  await heading('Sign in');
  await contains('Your session ended.');
  await reload('Sign in');
  console.log('PASS: admin regressions, three employee types, desktop/mobile navigation, charts, review history, milestones, empty/loading/error/retry, session loss, refresh and logout');
  }
} finally {
  socket?.close();
  edge?.kill();
  site?.httpServer.close();
  fixture.stdin.end();
  fixture.kill();
}
