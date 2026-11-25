// Compare javap semantic output; constant pool numbering is not an API change.
const fs=require('fs');
const dir='build/compat-1122/';
function classes(name){return fs.readFileSync(dir+name,'utf8').split(/(?=Compiled from )/).filter(Boolean);}
const a=classes('interfaces-old.txt'),b=classes('interfaces-new.txt');
const norm=s=>s.replace(/#\d+\s*/g,'# ').replace(/^\s*\d+:/gm,':').trim();
let out=[];
fs.writeFileSync(dir+'changed-non-goal-methods.txt','');
for(let i=0;i<a.length;i++){
  const x=a[i].split(/(?=^  (?:public|protected|private|static)[^\n]*[;{]\r?$)/m);
  const y=b[i].split(/(?=^  (?:public|protected|private|static)[^\n]*[;{]\r?$)/m);
  for(let k=0;k<x.length;k++)if(norm(x[k])!==norm(y[k]||'')){
    const cls=a[i].split('\n')[1].trim(),method=x[k].split('\n')[0].trim();
    out.push({cls,method});
    if(!method.includes('registerGoals')){
      fs.appendFileSync(dir+'changed-non-goal-methods.txt',cls+'\nOLD\n'+x[k]+'\nNEW\n'+y[k]+'\n');
    }
  }
}
fs.writeFileSync(dir+'method-changes.json',JSON.stringify(out,null,2));
console.log('Changed methods:',out.length,'; non-goal:',out.filter(r=>!r.method.includes('registerGoals')).length);
