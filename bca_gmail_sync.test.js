const fs=require("fs"),vm=require("vm"),assert=require("assert");
const [gsPath,tsvPath]=process.argv.slice(2);
const c={};vm.createContext(c);vm.runInContext(fs.readFileSync(gsPath,"utf8"),c);
const g=n=>vm.runInContext(n,c);
const rules=g("DEFAULT_RULES").map(([k,v])=>[k.toLowerCase(),v]);
// Same layout as the real email: each <td> on its own line, colon cell ": ", &nbsp; indents, an empty colon-less row.
const td=s=>`\r\n\t\t\t\t\t\t\t\t\t<td width="198" valign="top" style="Margin:0;font-size:14px;">${s}</td>`;
const mail=pairs=>'<html><head><link rel="stylesheet"></head><body><table>'+pairs.map(([k,v])=>
  v===null?`<tr>${td(k)}<td NOWRAP width="2"></td><td NOWRAP></td></tr>`:`\r\n<tr>${td(k)}${td(": ")}${td(v)}\r\n</tr>`).join("")+'</table></body></html>';
const row=p=>g("toRow_")(g("parseFields_")(mail(p)),rules);
const eq=(p,exp)=>{const r=row(p);assert.deepStrictEqual(JSON.parse(JSON.stringify(r)),exp);console.log("ok",r.slice(1,5).join(" | "));};

eq([["Status","Successful"],["Transaction Date","12 Nov 2026 19:05:10"],["Transaction Type","QRIS Payment"],["Payment to","Warung Sample Kopi"],["Total Payment","IDR 45,000.00"],["Reference No.","0000120261112190510000QRS0000000001"]],
 ["2026-11-12 19:05:10","QRIS Payment","Warung Sample Kopi","Food & Drink",45000,"0000120261112190510000QRS0000000001"]);
eq([["Status","Successful"],["Transaction Date","03 Nov 2026 10:00:00"],["Transfer Type","Transfer to CITIBANK"],["Beneficiary Account",null],["&nbsp; Beneficiary Name","PT. SHOPEE SAMPLE"],["Amount","IDR 300,000.00"],["Fee","IDR 2,500.00"],["Transfer Method","BI FAST"],["Reference No.","20261103SAMPLE00000000000001"]],
 ["2026-11-03 10:00:00","Transfer to CITIBANK (BI FAST)","PT. SHOPEE SAMPLE","Shopping",302500,"20261103SAMPLE00000000000001"]);
eq([["Status","Successful"],["Transaction Date","15 Nov 2026 12:00:00"],["Transfer Type","Transfer to BCA Virtual Account"],["Name","SAMPLE USER"],["Company/Product Name","PT VISIONET INTERNASIONAL / OVO"],["Pay Amount","IDR 150,000.00"],["Total Payment","IDR 150,000.00"],["Description",""],["Reference No.","0000120261115120000000TVA0000000002"]],
 ["2026-11-15 12:00:00","Transfer to BCA Virtual Account","PT VISIONET INTERNASIONAL / OVO","E-wallet Top-up",150000,"0000120261115120000000TVA0000000002"]);
eq([["Status","Successful"],["Transaction Date","18 Nov 2026 08:30:00"],["Transfer Type","Transfer to BCA Account"],["Beneficiary Name","BUDI SANTOSO"],["Transfer Amount","IDR 250,000.00"],["Remarks","-"],["Reference No.","0000120261118083000000TRF0000000003"]],
 ["2026-11-18 08:30:00","Transfer to BCA Account","BUDI SANTOSO","Transfer to People",250000,"0000120261118083000000TRF0000000003"]);
eq([["Status","Successful"],["Transaction Date","20 Nov 2026 11:00:00"],["Transaction Type","Flazz Top Up"],["Flazz Card Number","0000000000001234"],["Top Up Amount","IDR 100,000.00"],["Reference No.","00000000-0000-0000-0000-000000000004"]],
 ["2026-11-20 11:00:00","Flazz Top Up","Flazz card ...1234","E-wallet Top-up",100000,"00000000-0000-0000-0000-000000000004"]);
eq([["Status","Successful"],["Transaction Date","22 Nov 2026 20:15:00"],["Transaction Type","NFC Payment"],["Payment to","SAMPLE GELATO"],["Total Payment","IDR 60,000.00"],["Reference No.","000000000005"]],
 ["2026-11-22 20:15:00","NFC Payment","SAMPLE GELATO","Food & Drink",60000,"000000000005"]);
assert.strictEqual(row([["Status","Failed"],["Transaction Date","27 Nov 2026 20:31:47"],["Total Payment","IDR 1.00"],["Reference No.","x"]]),null);
console.log("ok failed email skipped");

// Optional: given a TSV export of your sheet, the rules must reproduce every category in it.
if (tsvPath) {
let diff=0;
for (const l of fs.readFileSync(tsvPath,"utf8").trim().split("\n")) {
  const [,t,p,cat]=l.split("\t");
  const type=t.startsWith("BI-FAST")?"Transfer to CITIBANK (BI FAST)":t;
  const got=g("categorize_")(p+" "+type,rules);
  if (got!==cat){diff++;console.log("DIFF",p,cat,"->",got);}
}
assert.strictEqual(diff,0); console.log("ok all categories match the sheet");
}
