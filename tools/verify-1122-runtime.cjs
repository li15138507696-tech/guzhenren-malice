// Runs in a project-owned 11.22 or sect-update test world.
const fs=require('fs'),path=require('path'),{spawn}=require('child_process');
const sect=process.argv.includes('--base-sect');
const label=sect?'Sect update':'11.22';
const testDir=process.argv.find(x=>x.startsWith('--test-dir='))?.slice('--test-dir='.length)||(sect?'runtime-sect-test':'runtime-1122-test');
const evidenceDir=process.argv.find(x=>x.startsWith('--evidence-dir='))?.slice('--evidence-dir='.length)||(sect?'compat-sect':'compat-1122');
if(![testDir,evidenceDir].every(x=>/^[a-zA-Z0-9_-]+$/.test(x)))throw Error('Expected project build directory names');
const root=path.resolve(__dirname,'..'),dir=path.join(root,'build',testDir),evidence=path.join(root,'build',evidenceDir);
fs.mkdirSync(evidence,{recursive:true});
const log=path.join(dir,'console.log'),cmd=path.join(dir,'commands.txt');
const steps=[
 ['boss','hundredtest boss','HUNDRED_BOSS SUMMARY PASS'],
 ['permissions','hundredtest permissions','PERMISSION_TEST DEDICATED SUMMARY PASS'],
 ['realms','hundredtest realms','HUNDRED_REALM SUMMARY PASS'],
 ['damage-drops','hundredtest realmdrop','HUNDRED_REALMDROP SUMMARY PASS'],
 ['direct-drops','hundredtest directdrop','HUNDRED_REALMDROP SUMMARY PASS'],
 ['loot-sources','hundredtest serverdropaudit','SERVER_DROP SUMMARY PASS'],
 ['rewards','hundredtest rewards','HUNDRED_REWARD SUMMARY PASS'],
 ['phases','hundredtest phases','HUNDRED_PHASE SUMMARY PASS'],
 ['spawn-diagnostics','hundredtest spawndiag','HUNDRED_SPAWNDIAG SUMMARY PASS'],
 ['main','guzhenren_malice hundred stop\nhundredtest run','HUNDRED_TEST SUMMARY PASS']
];
let offset=fs.existsSync(log)?fs.statSync(log).size:0,buf='',stage=-1,started=Date.now(),failed=false,finished=false;
const child=spawn(process.execPath,[path.join(root,'tools/server-harness.cjs'),'--neoforge259',sect?'--base-sect':'--base1122','--test-dir='+testDir],{cwd:root,stdio:'inherit',windowsHide:true});
function next(){
 if(stage>=0){fs.writeFileSync(path.join(evidence,steps[stage][0]+'-final.log'),buf);console.log(buf.match(new RegExp(steps[stage][2]+'.*'))?.[0]);}
 buf='';started=Date.now();stage++;
 if(stage===steps.length){finished=true;fs.appendFileSync(cmd,'save-all flush\nstop\n');return;}
 fs.appendFileSync(cmd,(stage===0?'gamerule doMobSpawning false\ngamerule randomTickSpeed 0\nhundredtest prepare\n':'')+steps[stage][1]+'\n');
 console.log('Running '+label+' '+steps[stage][0]);
}
const timer=setInterval(()=>{
 if(!fs.existsSync(log))return;
 const all=fs.readFileSync(log);if(all.length<offset)throw Error('Log truncated');
 buf+=all.subarray(offset).toString();offset=all.length;
 if(finished||failed)return;
 if(/java.lang.AssertionError|Encountered an unexpected exception|An unexpected error occurred trying to execute that command|HUNDRED_\w+ (?:SUMMARY )?FAIL|PERMISSION_TEST FAIL/.test(buf)||Date.now()-started>240000){
  failed=true;fs.writeFileSync(path.join(evidence,'batch-failure.log'),buf);console.error(label+' batch failed at '+(steps[stage]?.[0]||'startup'));fs.appendFileSync(cmd,'save-all flush\nstop\n');return;
 }
 if(stage<0?buf.includes('Done ('):buf.includes(steps[stage][2]))next();
},500);
child.on('exit',code=>{clearInterval(timer);console.log(label+' batch '+(finished&&!failed&&code===0?'PASS':'FAIL'));process.exit(finished&&!failed&&code===0?0:1);});
