/**
 * Vannamei Farm Manager - Google Sheets receiver
 *
 * Script Properties required:
 *   SPREADSHEET_ID = ID of the destination Google Spreadsheet
 *   API_TOKEN      = same secret token configured in the Android app
 *
 * Deploy as Web app, execute as the owner. Keep the token private.
 */
function doPost(e) {
  try {
    const body = JSON.parse((e && e.postData && e.postData.contents) || "{}");
    const props = PropertiesService.getScriptProperties();
    const expected = props.getProperty("API_TOKEN");
    const spreadsheetId = props.getProperty("SPREADSHEET_ID");

    if (!expected || !spreadsheetId || body.token !== expected) {
      return json_({ success: false, message: "Unauthorized or script not configured" });
    }

    const lock = LockService.getScriptLock();
    lock.waitLock(20000);
    try {
      const ss = SpreadsheetApp.openById(spreadsheetId);
      replaceSheet_(ss, "Kolam", ["ID Kolam", "Nama Kolam", "Luas (m2)", "Lokasi"],
        (body.ponds || []).map(x => [x.id, x.name, x.area, x.location]));
      replaceSheet_(ss, "Siklus", ["ID Siklus", "ID Kolam", "Nama Siklus", "Tanggal Tebar", "Benur (ekor)", "Target MBW (g)", "Status"],
        (body.cycles || []).map(x => [x.id, x.pond_id, x.name, x.start_date, x.seed, x.target, x.status]));
      replaceSheet_(ss, "Catatan", ["ID Catatan", "ID Siklus", "Jenis", "Tanggal", "Nilai", "Keterangan"],
        (body.logs || []).map(x => [x.id, x.cycle_id, x.type, x.date, x.value, x.note]));
      const meta = ss.getSheetByName("Sinkronisasi") || ss.insertSheet("Sinkronisasi");
      meta.clearContents();
      meta.getRange(1, 1, 2, 2).setValues([
        ["Status", "Waktu sinkronisasi"],
        ["Berhasil", new Date(Number(body.synced_at) || Date.now())]
      ]);
    } finally {
      lock.releaseLock();
    }
    return json_({ success: true, message: "Data synchronized" });
  } catch (err) {
    return json_({ success: false, message: String(err) });
  }
}

function replaceSheet_(ss, name, headers, rows) {
  const sheet = ss.getSheetByName(name) || ss.insertSheet(name);
  sheet.clearContents();
  const values = [headers].concat(rows);
  sheet.getRange(1, 1, values.length, headers.length).setValues(values);
  sheet.setFrozenRows(1);
  sheet.autoResizeColumns(1, headers.length);
}

function json_(value) {
  return ContentService.createTextOutput(JSON.stringify(value))
    .setMimeType(ContentService.MimeType.JSON);
}
