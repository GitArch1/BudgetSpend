// myBCA "Internet Transaction Journal" emails -> the Transactions tab of this spreadsheet.
// Install: open the spreadsheet > Extensions > Apps Script, paste this file, save, run syncAll once,
// then add a time-driven trigger for syncRecent (every hour).
// Columns written: Date | Type | Payee | Category | Amount (IDR) | Reference No. | Reviewed (left empty for the app) | Location
// Rows are matched by Reference No., so nothing is added twice and your manual category edits stay.

const QUERY = 'from:bca@bca.co.id subject:"Internet Transaction Journal"';
const TAB = 'Transactions';
const RULES_TAB = 'Rules';

// Seeded into the Rules tab on first run; edit them there. First match wins, matched against "payee type".
// Categories must be ones listed in Summary!A4:A11 so the totals pick them up.
const DEFAULT_RULES = [
  ['antam', 'Investment'], ['pluang', 'Investment'],
  ['/ ovo', 'E-wallet Top-up'], ['/ dana', 'E-wallet Top-up'], ['/ gopay', 'E-wallet Top-up'], ['/ shopeepay', 'E-wallet Top-up'], ['flazz', 'E-wallet Top-up'],
  ['transfer to bca account', 'Transfer to People'],
  ['tokopedia', 'Shopping'], ['shopee', 'Shopping'],
  ['midi', 'Groceries'], ['indomaret', 'Groceries'], ['alfamart', 'Groceries'],
  ['parkir', 'Transport'],
  ['barber', 'Personal Care'],
  // add your own shops in the sheet's Rules tab (these defaults are only written when it doesn't exist yet)
  // shortcut: any other QRIS/NFC payment is assumed to be food; fix odd ones with the dropdown or add a rule above.
  ['qris payment', 'Food & Drink'], ['nfc payment', 'Food & Drink'],
];

function syncRecent() { sync_(QUERY + ' newer_than:7d'); } // for the hourly trigger
function syncAll() { sync_(QUERY); }                         // one-off backfill of every BCA email

// Check without writing: reads your latest BCA email and logs the row the sync would produce.
function testOne() {
  const ss = SpreadsheetApp.getActive();
  const t = GmailApp.search(QUERY, 0, 1)[0];
  if (!t) return Logger.log('No BCA email found for: ' + QUERY);
  const m = t.getMessages().pop(); // newest email in the newest thread
  const f = parseFields_(m.getBody());
  const row = toRow_(f, getRules_(ss));
  Logger.log('Email: ' + m.getDate() + ' | fields read: ' + Object.keys(f).length);
  if (!row) return Logger.log('NOT READABLE, fields: ' + JSON.stringify(f));
  Logger.log('Row: ' + row.join(' | '));
  const sh = ss.getSheetByName(TAB);
  const refs = sh && sh.getLastRow() > 1 ? sh.getRange(2, 6, sh.getLastRow() - 1, 1).getValues().flat().map(String) : [];
  Logger.log(refs.includes(row[5]) ? 'Already in the sheet, so a sync would skip it. Working.' : 'Not in the sheet yet; syncRecent would add it.');
}

function sync_(query) {
  const ss = SpreadsheetApp.getActive();
  const sh = ss.getSheetByName(TAB);
  if (!sh) throw new Error('No tab named "' + TAB + '" in this spreadsheet.');
  const rules = getRules_(ss);
  const last = sh.getLastRow();
  const seen = new Set(last > 1 ? sh.getRange(2, 6, last - 1, 1).getValues().flat().map(String) : []);

  const rows = [];
  let skipped = 0;
  for (let start = 0; ; start += 100) {
    const threads = GmailApp.search(query, start, 100);
    if (!threads.length) break;
    for (const t of threads) {
      for (const m of t.getMessages()) { // BCA emails share a subject, so Gmail groups them in threads
        const f = parseFields_(m.getBody());
        const row = toRow_(f, rules);
        if (!row) { skipped++; continue; }
        if (seen.has(row[5])) continue;
        seen.add(row[5]);
        rows.push(row.concat([f['Merchant Location'] || ''])); // QRIS/NFC emails name the merchant's city
      }
    }
  }
  if (rows.length) {
    // Leading ' keeps long reference numbers as text; the date string is read in the spreadsheet's time zone.
    // Reviewed (G) stays empty so the app asks you about each new transaction
    sh.getRange(last + 1, 1, rows.length, 8).setValues(rows.map(r => [r[0], r[1], r[2], r[3], r[4], "'" + r[5], '', r[6]]));
    sh.getRange(2, 1, sh.getLastRow() - 1, 8).sort(1);
  }
  Logger.log('Added ' + rows.length + ' transactions; skipped ' + skipped + ' emails that were not successful or not readable.');
}

// BCA's table rows are <td>Label</td><td>: </td><td>Value</td>. Returns {Label: Value}.
function parseFields_(html) {
  const clean = s => s.replace(/<[^>]+>/g, '').replace(/&nbsp;/g, ' ').replace(/&amp;/g, '&').replace(/\s+/g, ' ').trim();
  const cell = '((?:(?!<td)[\\s\\S])*?)'; // a cell's content may not run into the next <td> (BCA has empty rows)
  const re = new RegExp('<td[^>]*>' + cell + '</td>\\s*<td[^>]*>\\s*:\\s*</td>\\s*<td[^>]*>' + cell + '</td>', 'gi');
  const f = {};
  let m;
  while ((m = re.exec(html))) {
    const k = clean(m[1]), v = clean(m[2]);
    if (k && v && !(k in f)) f[k] = v;
  }
  return f;
}

const MONTHS_ = { Jan: 1, Feb: 2, Mar: 3, Apr: 4, May: 5, Jun: 6, Jul: 7, Aug: 8, Sep: 9, Oct: 10, Nov: 11, Dec: 12 };
const idr_ = s => s ? Number(s.replace(/[^\d.]/g, '')) : 0;

// Returns [date, type, payee, category, amount, reference] or null if the email isn't a successful transaction.
function toRow_(f, rules) {
  if (f['Status'] !== 'Successful') return null;
  const d = (f['Transaction Date'] || '').match(/^(\d{1,2}) (\w{3}) (\d{4}) (\d\d:\d\d:\d\d)$/);
  if (!d || !MONTHS_[d[2]]) return null;
  const date = d[3] + '-' + String(MONTHS_[d[2]]).padStart(2, '0') + '-' + d[1].padStart(2, '0') + ' ' + d[4];

  let type = f['Transaction Type'] || f['Transfer Type'] || '';
  if (f['Transfer Method']) type += ' (' + f['Transfer Method'] + ')';
  const flazz = f['Flazz Card Number'];
  const payee = f['Payment to'] || f['Company/Product Name'] || f['Beneficiary Name'] ||
    (flazz ? 'Flazz card ...' + flazz.slice(-4) : '');
  // Total Payment already includes fees; plain transfers list the fee separately.
  const amount = f['Total Payment'] ? idr_(f['Total Payment'])
    : idr_(f['Transfer Amount'] || f['Top Up Amount'] || f['Amount']) + idr_(f['Fee']);
  const ref = f['Reference No.'];
  if (!ref || !amount) return null;
  return [date, type, payee, categorize_(payee + ' ' + type, rules), amount, ref];
}

function getRules_(ss) {
  let sh = ss.getSheetByName(RULES_TAB);
  if (!sh) {
    sh = ss.insertSheet(RULES_TAB);
    sh.getRange(1, 1, DEFAULT_RULES.length + 1, 2).setValues([['Keyword (payee or type contains)', 'Category'], ...DEFAULT_RULES]);
    sh.getRange('A1:B1').setFontWeight('bold');
    sh.setFrozenRows(1);
  }
  return sh.getDataRange().getValues().slice(1).filter(r => r[0] && r[1]).map(([k, c]) => [String(k).toLowerCase(), c]);
}

function categorize_(text, rules) {
  const t = text.toLowerCase();
  const hit = rules.find(([k]) => t.includes(k));
  return hit ? hit[1] : 'Uncategorized';
}
