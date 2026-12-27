// Short-lived parser process. Only selected Office XML parts are inflated, never written to disk.
import { fromBufferPromise } from 'yauzl';
import { DOMParser } from '@xmldom/xmldom';
import { buffer } from 'node:stream/consumers';

const decode = b => new TextDecoder('utf-8',{fatal:true}).decode(b);
const all = (root,tag) => Array.from(root.getElementsByTagNameNS('*',tag));
const runs = node => all(node,'t').map(n=>n.textContent).join('');

async function office(bytes,word) {
  const zip = await fromBufferPromise(Buffer.from(bytes),{lazyEntries:true});
  if (zip.entryCount>3000) throw Error();
  const sheets = [], strings = [];
  let remaining = 12*1024*1024;
  for await (const entry of zip.eachEntry()) {
    const name = entry.fileName;
    if (word ? name!=='word/document.xml' : !/^xl\/(sharedStrings|worksheets\/sheet\d+)\.xml$/.test(name)) continue;
    if ((remaining-=entry.uncompressedSize)<0) throw Error();
    const xml = decode(await buffer(await zip.openReadStreamPromise(entry)));
    if (/<!DOCTYPE/i.test(xml)) throw Error();
    const doc = new DOMParser().parseFromString(xml,'application/xml');
    if (word) return all(doc,'p').map(runs).join('\n');
    if (name==='xl/sharedStrings.xml') {
      for (const item of all(doc,'si')) strings.push(runs(item));
    } else sheets.push({name,doc});
  }
  return sheets.map(({name,doc})=>{
    const rows = all(doc,'row').map(row=>all(row,'c').map(cell=>{
      const v = all(cell,'v')[0]?.textContent ?? runs(cell);
      const text = cell.getAttribute('t')==='s' ? strings[Number(v)] : v;
      return text ? cell.getAttribute('r')+'='+text : '';
    }).filter(Boolean).join('\t')).filter(Boolean);
    return rows.length ? name+'\n'+rows.join('\n') : '';
  }).join('\n');
}

async function parse({bytes,name}) {
  if (/\.pdf$/i.test(name)) {
    const {getDocumentProxy,extractText} = await import('unpdf');
    const pdf = await getDocumentProxy(new Uint8Array(bytes),{isEvalSupported:false});
    if (pdf.numPages>150) throw Error();
    return (await extractText(pdf)).text.join('\n');
  }
  if (/\.(docx|xlsx)$/i.test(name)) return office(bytes,/\.docx$/i.test(name));
  const text = decode(bytes);
  if (text.includes('\0')) throw Error();
  return text;
}

process.once('message',async input=>{
  try { process.send((await parse(input)).trim().slice(0,48001)); }
  catch { process.send(null); }
});
