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
    if (name === KEYS_SHEET) sh.appendRow(['key','expires','hwid','created','active']);
    if (name === ADMINS_SHEET) sh.appendRow(['email','token']);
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
      var sh = sheet_(KEYS_SHEET);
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
        return json_({ok:true, key:key, expires:data[i][1] || 'forever', hwid:bound});
      }
      return json_({ok:false, error:'not_found'});
    }
    if (action === 'admin') {
      if (!isAdmin_(p.token)) return json_({ok:false, error:'forbidden'});
      var sub = String(p.op || 'list').toLowerCase();
      var ks = sheet_(KEYS_SHEET);
      if (sub === 'list') {
        return json_({ok:true, keys: ks.getDataRange().getValues().slice(1)});
      }
      if (sub === 'create') {
        var key = newKey_();
        var expires = p.expires || 'forever';
        ks.appendRow([key, expires, '', new Date(), true]);
        return json_({ok:true, key:key, expires:expires});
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
