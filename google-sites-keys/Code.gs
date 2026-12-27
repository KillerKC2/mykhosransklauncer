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

// Классы ключей: player — обычный игрок, developer — инструменты разработчика,
// cheat — чит-режим, tester — всё сразу.
var ROLES = ['player', 'developer', 'cheat', 'tester'];

function normalizeRole_(v) {
  var s = String(v == null ? '' : v).toLowerCase().trim();
  if (s === 'developer' || s === 'dev' || s === 'разработчик') return 'developer';
  if (s === 'cheat' || s === 'чит' || s === 'чит-ключ') return 'cheat';
  if (s === 'tester' || s === 'test' || s === 'тестер') return 'tester';
  return 'player';
}

var __callback = '';

function doGet(e) {
  var p = e && e.parameter ? e.parameter : {};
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
  if (s.substring(0, 12) !== 'iVBORw0KGgo') return '';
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

function isAdmin_(token) {
  if (!token) return false;
  var sh = sheet_(ADMINS_SHEET);
  var rows = sh.getDataRange().getValues();
  for (var i = 1; i < rows.length; i++) {
    if (String(rows[i][1]) === String(token)) return true;
  }
  return false;
}

function newKey_() {
  var s = '';
  for (var i = 0; i < 4; i++) s += Utilities.getUuid().replace(/-/g, '').substring(0, 4).toUpperCase();
  return 'MUKH-' + s.match(/.{1,4}/g).join('-');
}

function handle_(p) {
  var action = String(p.action || '').toLowerCase();
  try {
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
      if (!isAdmin_(p.token)) return json_({ok:false, error:'forbidden'});
      var sub = String(p.op || 'list').toLowerCase();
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
