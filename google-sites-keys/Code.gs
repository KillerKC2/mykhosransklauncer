/**
 * Мухосранск Ключи — бэкенд для Google Sites (Google Apps Script + Google Таблица).
 *
 * Как подключить:
 * 1. Создай Google Таблицу с листами "Keys" и "Admins".
 *    Лист Keys:    A=key, B=expires (YYYY-MM-DD или "forever"), C=hwid, D=created, E=active (TRUE/FALSE)
 *    Лист Admins:  A=email, B=token (секретная строка)
 * 2. Расширения → Apps Script → вставь этот файл → сохрани.
 * 3. Развернуть → Новое развёртывание → Веб-приложение:
 *    Запуск от имени: Я; Доступ: Все (или Все, у кого есть аккаунт Google — зависит от задачи).
 *    Скопируй URL вида https://script.google.com/macros/s/.../exec.
 * 4. На Google Sites добавь вставку «HTML» с формой входа/активации или используй URL напрямую:
 *    ?action=validate&key=КЛЮЧ&hwid=HWID
 *    ?action=admin&token=ТОКЕН (для просмотра/создания/удаления ключей)
 *
 * ВАЖНО: это учебный мини-бэкенд. Не храни приватные ключи в публичных таблицах,
 * ограничь доступ к таблице, а токены админов держи в секрете.
 */

var KEYS_SHEET = 'Keys';
var ADMINS_SHEET = 'Admins';
var SKINS_SHEET = 'Skins';
var INVITES_SHEET = 'Invites';
var SUPPORT_SHEET = 'Support';

// Классы ключей: player — обычный игрок, developer — инструменты разработчика,
// cheat — чит-режим, tester — всё сразу. admin — админ-ключ (создаётся только
// в админ-панели, в одноразовых ссылках не выдаётся).
var ROLES = ['player', 'developer', 'cheat', 'tester'];
var ADMIN_ROLE = 'admin';

function normalizeRole_(v) {
  var s = String(v == null ? '' : v).toLowerCase().trim();
  if (s === 'admin' || s === 'админ' || s === 'админ-ключ' || s === 'admin-key') return 'admin';
  if (s === 'developer' || s === 'dev' || s === 'разработчик') return 'developer';
  if (s === 'cheat' || s === 'чит' || s === 'чит-ключ') return 'cheat';
  if (s === 'tester' || s === 'test' || s === 'тестер') return 'tester';
  return 'player';
}

var __callback = '';

function doGet(e) {
  var p = e && e.parameter ? e.parameter : {};
  if (p.invite && !p.action) {
    return renderInvitePage_(String(p.invite));
  }
  __callback = p.callback || '';
  return handle_(p);
}

function doPost(e) {
  var p = {};
  try { p = JSON.parse(e.postData.contents || '{}'); } catch (err) {}
  __callback = p.callback || (e && e.parameter && e.parameter.callback) || '';
  return handle_(p);
}

function json_(obj) {
  if (__callback) {
    var cb = String(__callback).replace(/[^A-Za-z0-9_.$]/g, '');
    if (cb) {
      return ContentService.createTextOutput(cb + '(' + JSON.stringify(obj) + ');')
        .setMimeType(ContentService.MimeType.JAVASCRIPT);
    }
  }
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

function sheet_(name) {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var sh = ss.getSheetByName(name);
  if (!sh) { sh = ss.insertSheet(name); }
  if (sh.getLastRow() === 0) {
    if (name === KEYS_SHEET) sh.appendRow(['key','expires','hwid','created','active','role']);
    if (name === ADMINS_SHEET) sh.appendRow(['email','token']);
    if (name === SKINS_SHEET) sh.appendRow(['nick','png','updated']);
    if (name === INVITES_SHEET) sh.appendRow(['token','expires_ms','created','used','used_at','session','used_roles']);
    if (name === SUPPORT_SHEET) sh.appendRow(['ticket','id','created_ms','sender','author','text','read','hwid']);
  }
  return sh;
}

function keyActive_(key) {
  var k = String(key || '').trim();
  if (!k) return false;
  var sh = ensureKeysSchema_();
  var rows = sh.getDataRange().getValues();
  for (var i = 1; i < rows.length; i++) {
    if (String(rows[i][0]).trim() !== k) continue;
    if (rows[i][4] === false || String(rows[i][4]).toLowerCase() === 'false') return false;
    var exp = String(rows[i][1] || '').trim().toLowerCase();
    if (exp && exp !== 'forever') {
      var end = new Date(exp);
      if (!isNaN(end.getTime()) && end.getTime() < Date.now()) return false;
    }
    return true;
  }
  return false;
}

function cleanSkinPng_(v) {
  var s = String(v || '').trim();
  var comma = s.indexOf(',');
  if (comma >= 0) s = s.substring(comma + 1);
  s = s.replace(/\s+/g, '');
  if (s.length < 50 || s.length > 90000) return '';
  if (s.indexOf('iVBORw0KGgo') !== 0) return '';
  if (!/^[A-Za-z0-9+/=]+$/.test(s)) return '';
  return s;
}

// Проверяет, что в листе Keys есть колонка role, и заполняет её у старых строк.
function ensureKeysSchema_() {
  var sh = sheet_(KEYS_SHEET);
  var last = sh.getLastRow();
  if (last < 1) return sh;
  var h = sh.getRange(1, 6).getValue();
  if (String(h || '').trim().toLowerCase() !== 'role') {
    sh.getRange(1, 6).setValue('role');
  }
  if (last > 1) {
    var range = sh.getRange(2, 6, last - 1, 1);
    var vals = range.getValues();
    var changed = false;
    for (var i = 0; i < vals.length; i++) {
      if (String(vals[i][0] || '').trim() === '') {
        vals[i][0] = 'player';
        changed = true;
      } else {
        var norm = normalizeRole_(vals[i][0]);
        if (norm !== String(vals[i][0])) {
          vals[i][0] = norm;
          changed = true;
        }
      }
    }
    if (changed) range.setValues(vals);
  }
  return sh;
}

// Администратором считается либо токен из листа Admins, либо активный ключ
// класса admin из таблицы Keys (админ-ключ, активированный в лаунчере).
function isAdmin_(token, hwid) {
  var t = String(token || '').trim();
  if (!t) return false;
  var sh = sheet_(ADMINS_SHEET);
  var rows = sh.getDataRange().getValues();
  for (var i = 1; i < rows.length; i++) {
    if (String(rows[i][1]).trim() === t) return true;
  }
  var ks = ensureKeysSchema_();
  var krows = ks.getDataRange().getValues();
  for (var j = 1; j < krows.length; j++) {
    if (String(krows[j][0]).trim() !== t) continue;
    if (normalizeRole_(krows[j][5]) !== ADMIN_ROLE) return false;
    if (krows[j][4] === false || String(krows[j][4]).toLowerCase() === 'false') return false;
    var exp = String(krows[j][1] || '').trim().toLowerCase();
    if (exp && exp !== 'forever') {
      var end = new Date(exp);
      if (!isNaN(end.getTime()) && end.getTime() < Date.now()) return false;
    }
    var bound = String(krows[j][2] || '').trim();
    var reqHwid = String(hwid || '').trim();
    if (bound && reqHwid && bound !== reqHwid) return false;
    return true;
  }
  return false;
}

function isKeyAdmin_(key) {
  var k = String(key || '').trim();
  if (!k) return false;
  var ks = ensureKeysSchema_();
  var rows = ks.getDataRange().getValues();
  for (var i = 1; i < rows.length; i++) {
    if (String(rows[i][0]).trim() === k) return normalizeRole_(rows[i][5]) === ADMIN_ROLE;
  }
  return false;
}

function newKey_() {
  var s = '';
  for (var i = 0; i < 4; i++) s += Utilities.getUuid().replace(/-/g, '').substring(0, 4).toUpperCase();
  return 'MUKH-' + s.match(/.{1,4}/g).join('-');
}

function webAppUrl_() {
  var u = '';
  try { u = ScriptApp.getService().getUrl(); } catch (err) {}
  if (!u) u = 'https://script.google.com/macros/s/AKfycbwhV0PFBHbbhBKjYuGkAF9MrmA62pmlSlZlyQG6E42QAFtRZXybuV_4MTysQmbbayMH/exec';
  return u;
}

function newInviteToken_() {
  return 'INV-' + Utilities.getUuid().replace(/-/g, '').toUpperCase();
}

function inviteFind_(sh, token) {
  var t = String(token || '').trim();
  if (!t) return -1;
  var rows = sh.getDataRange().getValues();
  for (var i = 1; i < rows.length; i++) {
    if (String(rows[i][0] || '').trim() === t) return i + 1;
  }
  return -1;
}

function inviteCreate_(minutes) {
  var mins = parseInt(minutes, 10);
  if (isNaN(mins) || mins < 1) mins = 1440;
  if (mins > 10080) mins = 10080;
  var sh = sheet_(INVITES_SHEET);
  var token = newInviteToken_();
  var now = Date.now();
  var exp = now + mins * 60000;
  sh.appendRow([token, exp, new Date(), false, '', '', '']);
  var url = webAppUrl_() + '?invite=' + encodeURIComponent(token);
  return {ok:true, token:token, url:url, expires_ms:exp, expires:new Date(exp).toISOString(), minutes:mins};
}

function inviteList_() {
  var sh = sheet_(INVITES_SHEET);
  var rows = sh.getDataRange().getValues();
  var base = webAppUrl_();
  var out = [];
  for (var i = rows.length - 1; i >= 1 && out.length < 30; i--) {
    var token = String(rows[i][0] || '').trim();
    if (!token) continue;
    var exp = Number(rows[i][1] || 0);
    var used = rows[i][3] === true || String(rows[i][3]).toLowerCase() === 'true';
    out.push({
      token: token,
      url: base + '?invite=' + encodeURIComponent(token),
      expires_ms: exp,
      expires: exp ? new Date(exp).toISOString() : '',
      created: rows[i][2] ? new Date(rows[i][2]).toISOString() : '',
      used: used,
      used_roles: String(rows[i][6] || '')
    });
  }
  return {ok:true, invites:out, url:base};
}

function inviteOpen_(token) {
  var t = String(token || '').trim().replace(/[^A-Za-z0-9_-]/g, '');
  if (!t) return {ok:false, error:'no_token'};
  var sh = sheet_(INVITES_SHEET);
  var idx = inviteFind_(sh, t);
  if (idx < 1) return {ok:false, error:'not_found'};
  var rows = sh.getDataRange().getValues();
  var row = rows[idx - 1];
  var exp = Number(row[1] || 0);
  var used = row[3] === true || String(row[3]).toLowerCase() === 'true';
  if (used) return {ok:false, error:'used'};
  if (exp && Date.now() > exp) return {ok:false, error:'expired'};
  var session = 'S-' + Utilities.getUuid().replace(/-/g, '');
  sh.getRange(idx, 4).setValue(true);
  sh.getRange(idx, 5).setValue(new Date());
  sh.getRange(idx, 6).setValue(session);
  sh.getRange(idx, 7).setValue('');
  return {ok:true, token:t, session:session, expires_ms:exp, expires:exp ? new Date(exp).toISOString() : '', roles:ROLES.slice(), used_roles:[]};
}

function inviteGenerate_(token, session, role) {
  var t = String(token || '').trim().replace(/[^A-Za-z0-9_-]/g, '');
  var s = String(session || '').trim();
  var r = String(role || '').toLowerCase().trim();
  if (!t) return {ok:false, error:'no_token'};
  if (ROLES.indexOf(r) < 0) return {ok:false, error:'bad_role'};
  var sh = sheet_(INVITES_SHEET);
  var idx = inviteFind_(sh, t);
  if (idx < 1) return {ok:false, error:'not_found'};
  var rows = sh.getDataRange().getValues();
  var row = rows[idx - 1];
  var used = row[3] === true || String(row[3]).toLowerCase() === 'true';
  if (!used) return {ok:false, error:'not_opened'};
  var storedSession = String(row[5] || '').trim();
  if (!storedSession || storedSession !== s) return {ok:false, error:'invalid_session'};
  var exp = Number(row[1] || 0);
  if (exp && Date.now() > exp) return {ok:false, error:'expired'};
  var usedRoles = String(row[6] || '').split(',').map(function (x) { return x.trim(); }).filter(function (x) { return x; });
  if (usedRoles.indexOf(r) >= 0) return {ok:false, error:'role_used'};
  if (usedRoles.length >= ROLES.length) return {ok:false, error:'limit_reached'};
  var key = newKey_();
  var ks = ensureKeysSchema_();
  ks.appendRow([key, 'forever', '', new Date(), true, r]);
  usedRoles.push(r);
  sh.getRange(idx, 7).setValue(usedRoles.join(','));
  var remaining = ROLES.filter(function (x) { return usedRoles.indexOf(x) < 0; });
  return {ok:true, key:key, role:r, expires:'forever', used_roles:usedRoles, remaining:remaining};
}

function inviteOpenClient(token) {
  try { return inviteOpen_(token); } catch (err) { return {ok:false, error:String(err)}; }
}

function inviteGenerateClient(token, session, role) {
  try { return inviteGenerate_(token, session, role); } catch (err) { return {ok:false, error:String(err)}; }
}

function renderInvitePage_(token) {
  var tokenJs = JSON.stringify(String(token || '').replace(/[^A-Za-z0-9_-]/g, ''));
  var html = `<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Мухосранск — временная ссылка</title>
<style>
:root{--bg:#080a12;--card:#121522;--line:#2a3148;--accent:#ff8a1f;--accent2:#ffb45c;--text:#eef1fa;--muted:#9aa3bd;--red:#ff5a6e;--green:#4ade80}
*{box-sizing:border-box}body{margin:0;min-height:100vh;background:radial-gradient(900px 500px at 20% 0%,#1b2040,#080a12 70%);color:var(--text);font-family:Segoe UI,Arial,sans-serif;display:flex;align-items:center;justify-content:center;padding:24px}
.card{width:min(680px,100%);background:linear-gradient(180deg,var(--card),#0f1220);border:1px solid var(--line);border-radius:18px;padding:24px;box-shadow:0 12px 40px rgba(0,0,0,.35)}
.brand{color:var(--accent);font-size:12px;letter-spacing:1.5px;font-weight:700;margin-bottom:8px}
h1{margin:0 0 8px;font-size:24px}.sub{color:var(--muted);font-size:14px;line-height:1.45;margin:0 0 16px}
.msg{padding:12px 14px;border-radius:12px;background:#101525;border:1px solid var(--line);color:var(--muted);font-size:14px;margin:12px 0}
.msg.ok{color:var(--green);border-color:#24573d}.msg.err{color:#ffb3bd;border-color:#6e2835}
.hide{display:none}.small{font-size:12px;color:var(--muted)}
.roles{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-top:14px}
@media(max-width:520px){.roles{grid-template-columns:1fr}}
button{padding:12px 14px;border-radius:11px;border:1px solid var(--line);background:#1a2033;color:var(--text);cursor:pointer;font-weight:600;font-size:14px}
button:hover:not(:disabled){border-color:var(--accent);color:#fff}
button.primary{background:linear-gradient(135deg,var(--accent),var(--accent2));color:#141414;border:0}
button:disabled{opacity:.55;cursor:default}
.keybox{margin-top:16px;padding:14px;border:1px solid #24573d;border-radius:12px;background:#0d1a16}
.keysrc{font-size:12px;color:var(--green);margin-bottom:6px}.keyval{font-family:Consolas,monospace;font-size:18px;letter-spacing:.5px;word-break:break-all;margin-bottom:10px;user-select:all}
</style>
</head>
<body>
<div class="card">
  <div class="brand">МУХОСРАНСК · ВРЕМЕННАЯ ССЫЛКА</div>
  <h1>Получи свои ключи</h1>
  <p class="sub">Ссылка одноразовая. За этот заход можно получить до 4 ключей — по одному каждого типа: Игрок, Разработчик, Чит-ключ, Тестер.</p>
  <div id="status" class="msg">Проверяю ссылку...</div>
  <div id="panel" class="hide">
    <div id="who" class="small"></div>
    <div id="roles" class="roles"></div>
    <div id="result"></div>
  </div>
</div>
<script>
var TOKEN = ${tokenJs};
var SESSION = '';
var lastKey = '';
var ROLE_NAMES = {player:'Игрок', developer:'Разработчик', cheat:'Чит-ключ', tester:'Тестер'};
var ROLES = ['player','developer','cheat','tester'];
var usedRoles = [];
function el(id){ return document.getElementById(id); }
function setStatus(text, cls){
  var s = el('status');
  s.textContent = text;
  s.className = 'msg' + (cls ? ' ' + cls : '');
  s.classList.remove('hide');
}
function renderRoles(){
  var box = el('roles');
  box.innerHTML = '';
  ROLES.forEach(function(role){
    var used = usedRoles.indexOf(role) >= 0;
    var b = document.createElement('button');
    b.type = 'button';
    b.textContent = (used ? '✓ ' : '') + ROLE_NAMES[role] + (used ? ' — получен' : ' — получить ключ');
    b.disabled = used;
    if (!used) b.className = 'primary';
    b.onclick = function(){ generate(role); };
    box.appendChild(b);
  });
}
function copyKey(){
  if (!lastKey) return;
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(lastKey).then(function(){ setStatus('Ключ скопирован в буфер обмена.', 'ok'); }, function(){});
  } else {
    var t = document.createElement('textarea'); t.value = lastKey; document.body.appendChild(t); t.select();
    try { document.execCommand('copy'); setStatus('Ключ скопирован.', 'ok'); } catch (e) {}
    document.body.removeChild(t);
  }
}
function generate(role){
  if (!SESSION || usedRoles.indexOf(role) >= 0) return;
  setStatus('Генерирую ключ...', '');
  google.script.run
    .withSuccessHandler(function(r){
      if (r && r.ok) {
        usedRoles = r.used_roles || usedRoles.concat([role]);
        renderRoles();
        lastKey = r.key;
        var rem = (r.remaining || []).length;
        el('result').innerHTML = '<div class="keybox"><div class="keysrc">Ключ · ' + ROLE_NAMES[r.role] + '</div><div class="keyval" id="lastkey"></div><button type="button" class="primary" onclick="copyKey()">Скопировать ключ</button></div>';
        el('lastkey').textContent = r.key;
        setStatus('Ключ создан. Осталось типов: ' + rem + '.', 'ok');
      } else {
        var err = (r && r.error) || 'ошибка';
        if (err === 'role_used') setStatus('Этот ключ уже был получен по этой ссылке.', 'err');
        else if (err === 'expired') setStatus('Срок действия ссылки истёк.', 'err');
        else if (err === 'limit_reached') setStatus('Все 4 ключа уже получены.', 'err');
        else setStatus('Ошибка: ' + err, 'err');
      }
    })
    .withFailureHandler(function(e){ setStatus('Ошибка сети: ' + (e && e.message ? e.message : e), 'err'); })
    .inviteGenerateClient(TOKEN, SESSION, role);
}
function onOpened(r){
  if (r && r.ok) {
    SESSION = r.session || '';
    usedRoles = r.used_roles || [];
    el('status').classList.add('hide');
    el('panel').classList.remove('hide');
    el('who').textContent = 'Ссылка активна. Выбери класс ключа — каждый можно получить только один раз.';
    renderRoles();
  } else {
    var err = (r && r.error) || 'ошибка';
    var map = {
      used: 'Эта ссылка уже была использована. Попроси у администратора новую ссылку.',
      expired: 'Срок действия ссылки истёк. Попроси у администратора новую ссылку.',
      not_found: 'Ссылка не найдена или недействительна.',
      no_token: 'Ссылка неполная. Попроси новую ссылку.'
    };
    setStatus(map[err] || ('Ошибка: ' + err), 'err');
  }
}
google.script.run
  .withSuccessHandler(onOpened)
  .withFailureHandler(function(e){ setStatus('Ошибка сети: ' + (e && e.message ? e.message : e), 'err'); })
  .inviteOpenClient(TOKEN);
</script>
</body>
</html>`;
  return HtmlService.createHtmlOutput(html)
    .setTitle('Мухосранск — временная ссылка')
    .setXFrameOptionsMode(HtmlService.XFrameOptionsMode.ALLOWALL);
}

// ---------- Поддержка (двусторонний чат: лаунчер/сайт ↔ админ) ----------

function supportTicketFor_(hwid) {
  var h = String(hwid || '').trim().toUpperCase().replace(/[^A-Z0-9]/g, '');
  if (!h) h = 'UNKNOWN';
  return 'SUP-' + h.substring(0, 28);
}

function supportNotify_(ticket, nick, text) {
  try {
    var adm = sheet_(ADMINS_SHEET).getDataRange().getValues();
    var sent = {};
    for (var i = 1; i < adm.length; i++) {
      var email = String(adm[i][0] || '').trim();
      if (!email || email.indexOf('@') <= 0 || sent[email]) continue;
      sent[email] = true;
      MailApp.sendEmail(email,
        'Мухосранск — сообщение в поддержку (' + ticket + ')',
        'От: ' + nick + '\nТикет: ' + ticket + '\n\n' + text +
        '\n\nОтветить можно в админ-панели сайта или в лаунчере (админ-ключ).');
    }
  } catch (err) {}
}

function supportSend_(p) {
  var text = String(p.text || '').trim();
  if (!text) return {ok:false, error:'no_text'};
  if (text.length > 2000) text = text.substring(0, 2000);
  var hwid = String(p.hwid || '').trim();
  if (!hwid) return {ok:false, error:'no_hwid'};
  var nick = String(p.nick || 'Игрок').trim().substring(0, 32) || 'Игрок';
  var ticket = supportTicketFor_(hwid);
  var sh = sheet_(SUPPORT_SHEET);
  var id = 'M-' + Utilities.getUuid().replace(/-/g, '').substring(0, 12);
  var now = Date.now();
  sh.appendRow([ticket, id, now, 'user', nick, text, false, hwid]);
  supportNotify_(ticket, nick, text);
  var pulled = supportPull_({hwid:hwid});
  pulled.sent_id = id;
  return pulled;
}

function supportPull_(p) {
  var ticket = supportTicketFor_(p.hwid);
  var sh = sheet_(SUPPORT_SHEET);
  var rows = sh.getDataRange().getValues();
  var out = [];
  for (var i = 1; i < rows.length; i++) {
    if (String(rows[i][0] || '').trim() !== ticket) continue;
    var sender = String(rows[i][3] || '');
    var isRead = rows[i][6] === true || String(rows[i][6]).toLowerCase() === 'true';
    if (sender === 'admin' && !isRead) sh.getRange(i + 1, 7).setValue(true);
    out.push({
      id: String(rows[i][1] || ''),
      created_ms: Number(rows[i][2] || 0),
      sender: sender,
      author: String(rows[i][4] || ''),
      text: String(rows[i][5] || '')
    });
  }
  if (out.length > 300) out = out.slice(out.length - 300);
  return {ok:true, ticket:ticket, messages:out};
}

function supportList_() {
  var sh = sheet_(SUPPORT_SHEET);
  var rows = sh.getDataRange().getValues();
  var map = {};
  var list = [];
  for (var i = 1; i < rows.length; i++) {
    var ticket = String(rows[i][0] || '').trim();
    if (!ticket) continue;
    var t = map[ticket];
    if (!t) {
      t = {ticket:ticket, nick:'', hwid:String(rows[i][7] || ''), last:'', updated_ms:0, unread:0, total:0};
      map[ticket] = t;
      list.push(t);
    }
    var sender = String(rows[i][3] || '');
    var text = String(rows[i][5] || '');
    var ts = Number(rows[i][2] || 0);
    var isRead = rows[i][6] === true || String(rows[i][6]).toLowerCase() === 'true';
    if (sender === 'user') {
      t.nick = String(rows[i][4] || t.nick || 'Игрок');
      if (!isRead) t.unread++;
    }
    if (ts >= t.updated_ms) { t.updated_ms = ts; t.last = text; }
    t.total++;
  }
  list.sort(function (a, b) { return b.updated_ms - a.updated_ms; });
  return {ok:true, tickets:list};
}

function supportMessages_(ticket) {
  var tk = String(ticket || '').trim();
  if (!tk) return {ok:false, error:'no_ticket'};
  var sh = sheet_(SUPPORT_SHEET);
  var rows = sh.getDataRange().getValues();
  var out = [];
  var hwid = '';
  var nick = '';
  for (var i = 1; i < rows.length; i++) {
    if (String(rows[i][0] || '').trim() !== tk) continue;
    var sender = String(rows[i][3] || '');
    var isRead = rows[i][6] === true || String(rows[i][6]).toLowerCase() === 'true';
    if (sender === 'user' && !isRead) sh.getRange(i + 1, 7).setValue(true);
    if (sender === 'user' && !nick) nick = String(rows[i][4] || '');
    if (!hwid) hwid = String(rows[i][7] || '');
    out.push({
      id: String(rows[i][1] || ''),
      created_ms: Number(rows[i][2] || 0),
      sender: sender,
      author: String(rows[i][4] || ''),
      text: String(rows[i][5] || '')
    });
  }
  if (!out.length) return {ok:false, error:'not_found'};
  if (out.length > 300) out = out.slice(out.length - 300);
  return {ok:true, ticket:tk, nick:nick, hwid:hwid, messages:out};
}

function supportDelete_(ticket) {
  var tk = String(ticket || '').trim();
  if (!tk) return {ok:false, error:'no_ticket'};
  var sh = sheet_(SUPPORT_SHEET);
  var rows = sh.getDataRange().getValues();
  var n = 0;
  for (var i = rows.length - 1; i >= 1; i--) {
    if (String(rows[i][0] || '').trim() === tk) { sh.deleteRow(i + 1); n++; }
  }
  return {ok:true, deleted:tk, count:n};
}

function supportReply_(ticket, text) {
  var tk = String(ticket || '').trim();
  var body = String(text || '').trim();
  if (!tk) return {ok:false, error:'no_ticket'};
  if (!body) return {ok:false, error:'no_text'};
  if (body.length > 2000) body = body.substring(0, 2000);
  var sh = sheet_(SUPPORT_SHEET);
  var rows = sh.getDataRange().getValues();
  var hwid = '';
  for (var i = 1; i < rows.length; i++) {
    if (String(rows[i][0] || '').trim() === tk) { hwid = String(rows[i][7] || ''); break; }
  }
  if (!hwid) return {ok:false, error:'not_found'};
  var id = 'M-' + Utilities.getUuid().replace(/-/g, '').substring(0, 12);
  sh.appendRow([tk, id, Date.now(), 'admin', 'Администратор', body, false, hwid]);
  return {ok:true, ticket:tk, id:id};
}

function handle_(p) {
  var action = String(p.action || '').toLowerCase();
  try {
    if (action === 'invite_open') {
      return json_(inviteOpen_(p.token));
    }
    if (action === 'invite_generate') {
      return json_(inviteGenerate_(p.token, p.session, p.role));
    }
    if (action === 'support_send') {
      return json_(supportSend_(p));
    }
    if (action === 'support_pull') {
      return json_(supportPull_(p));
    }
    if (action === 'validate' || action === 'activate') {
      var key = String(p.key || '').trim();
      var hwid = String(p.hwid || '').trim();
      if (!key) return json_({ok:false, error:'no_key'});
      var sh = ensureKeysSchema_();
      var data = sh.getDataRange().getValues();
      for (var i = 1; i < data.length; i++) {
        if (String(data[i][0]).trim() !== key) continue;
        if (data[i][4] === false || String(data[i][4]).toLowerCase() === 'false') {
          return json_({ok:false, error:'disabled'});
        }
        var exp = String(data[i][1] || '').trim().toLowerCase();
        if (exp && exp !== 'forever') {
          var end = new Date(exp);
          if (!isNaN(end.getTime()) && end.getTime() < Date.now()) return json_({ok:false, error:'expired'});
        }
        var bound = String(data[i][2] || '').trim();
        if (!bound && hwid) { sh.getRange(i + 1, 3).setValue(hwid); bound = hwid; }
        if (bound && hwid && bound !== hwid) return json_({ok:false, error:'hwid_mismatch'});
        return json_({ok:true, key:key, expires:data[i][1] || 'forever', hwid:bound, role:normalizeRole_(data[i][5])});
      }
      return json_({ok:false, error:'not_found'});
    }
    if (action === 'skin_get') {
      var nickGet = String(p.nick || '').trim().toLowerCase();
      if (!nickGet) return json_({ok:false, error:'no_nick'});
      var sks = sheet_(SKINS_SHEET);
      var srows = sks.getDataRange().getValues();
      for (var si = 1; si < srows.length; si++) {
        if (String(srows[si][0] || '').trim().toLowerCase() === nickGet) {
          return json_({ok:true, nick:String(srows[si][0]), png:String(srows[si][1] || '')});
        }
      }
      return json_({ok:false, error:'not_found'});
    }
    if (action === 'skin_set') {
      if (!keyActive_(p.key)) return json_({ok:false, error:'forbidden'});
      var nickSet = String(p.nick || '').trim().replace(/[^A-Za-z0-9_]/g, '').substring(0, 16);
      if (!nickSet) return json_({ok:false, error:'no_nick'});
      var pngSet = cleanSkinPng_(p.png);
      if (!pngSet) return json_({ok:false, error:'bad_png'});
      var sksSet = sheet_(SKINS_SHEET);
      var rset = sksSet.getDataRange().getValues();
      var found = -1;
      for (var rj = 1; rj < rset.length; rj++) {
        if (String(rset[rj][0] || '').trim().toLowerCase() === nickSet.toLowerCase()) { found = rj + 1; break; }
      }
      if (found > 0) {
        sksSet.getRange(found, 1).setValue(nickSet);
        sksSet.getRange(found, 2).setValue(pngSet);
        sksSet.getRange(found, 3).setValue(new Date());
      } else {
        sksSet.appendRow([nickSet, pngSet, new Date()]);
      }
      return json_({ok:true, nick:nickSet});
    }
    if (action === 'skin_delete') {
      if (!keyActive_(p.key)) return json_({ok:false, error:'forbidden'});
      var nickDel = String(p.nick || '').trim().toLowerCase();
      if (!nickDel) return json_({ok:false, error:'no_nick'});
      var sksDel = sheet_(SKINS_SHEET);
      var rdel = sksDel.getDataRange().getValues();
      for (var rk = rdel.length - 1; rk >= 1; rk--) {
        if (String(rdel[rk][0] || '').trim().toLowerCase() === nickDel) sksDel.deleteRow(rk + 1);
      }
      return json_({ok:true, deleted:nickDel});
    }
    if (action === 'admin') {
      if (!isAdmin_(p.token, p.hwid)) return json_({ok:false, error:'forbidden'});
      var sub = String(p.op || 'list').toLowerCase();
      if (sub === 'invite_create') {
        return json_(inviteCreate_(p.minutes));
      }
      if (sub === 'invite_list') {
        return json_(inviteList_());
      }
      if (sub === 'support_list') {
        return json_(supportList_());
      }
      if (sub === 'support_messages') {
        return json_(supportMessages_(p.ticket));
      }
      if (sub === 'support_reply') {
        return json_(supportReply_(p.ticket, p.text));
      }
      if (sub === 'support_delete') {
        return json_(supportDelete_(p.ticket));
      }
      var ks = ensureKeysSchema_();
      if (sub === 'list') {
        return json_({ok:true, keys: ks.getDataRange().getValues().slice(1)});
      }
      if (sub === 'create') {
        var key = newKey_();
        var expires = p.expires || 'forever';
        var role = normalizeRole_(p.role);
        ks.appendRow([key, expires, '', new Date(), true, role]);
        return json_({ok:true, key:key, expires:expires, role:role});
      }
      if (sub === 'set_role') {
        var roleRows = ks.getDataRange().getValues();
        var wantRole = normalizeRole_(p.role);
        for (var r = 1; r < roleRows.length; r++) {
          if (String(roleRows[r][0]) === String(p.key || '')) {
            ks.getRange(r + 1, 6).setValue(wantRole);
            return json_({ok:true, key:p.key, role:wantRole});
          }
        }
        return json_({ok:false, error:'not_found'});
      }
      if (sub === 'delete') {
        var rows = ks.getDataRange().getValues();
        for (var j = 1; j < rows.length; j++) {
          if (String(rows[j][0]) === String(p.key || '')) {
            ks.deleteRow(j + 1);
            return json_({ok:true, deleted:p.key});
          }
        }
        return json_({ok:false, error:'not_found'});
      }
      if (sub === 'set_active') {
        var rr = ks.getDataRange().getValues();
        var act = p.active === true || String(p.active).toLowerCase() === 'true';
        for (var k = 1; k < rr.length; k++) {
          if (String(rr[k][0]) === String(p.key || '')) {
            ks.getRange(k + 1, 5).setValue(act);
            return json_({ok:true, key:p.key, active:act});
          }
        }
        return json_({ok:false, error:'not_found'});
      }
      return json_({ok:false, error:'unknown_op'});
    }
    return json_({ok:false, error:'unknown_action'});
  } catch (err) {
    return json_({ok:false, error:String(err)});
  }
}
