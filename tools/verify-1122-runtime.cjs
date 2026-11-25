// Only the project-owned fresh 11.22 world. Do not point this at a user server.
const fs=require('fs'),path=require('path'),{spawn}=require('child_process');
const root=path.resolve(__dirname,'..'),dir=path.join(root,'build/runtime-1122-test');
const log=path.join(dir,'console.log'),cmd=path.join(dir,'commands.txt');
const steps=[
 ['boss','hundredtest boss','HUNDRED_BOSS SUMMARY PASS'],
 ['permissions','hundredtest permissions','PERMISSION_TEST DEDICATED SUMMARY PASS'],
 ['realms','hundredtest realms','HUNDRED_REALM SUMMARY PASS'],
 ['damage-drops','hundredtest realmdrop','HUNDRED_REALMDROP SUMMARY PASS'],
 ['direct-drops','hundredtest directdrop','HUNDRED_REALMDROP SUMMARY PASS'],
 ['loot-sources','hundredtest serverdropaudit','SERVER_DROP SUMMARY PASS'],
 ['rewards','hundredtest rewards','HUNDRED_REWARD SUMMARY PASS'],
 ['main','guzhenren_malice hundred stop\nhundredtest run','HUNDRED_TEST SUMMARY PASS']
];
let offset=fs.existsSync(log)?fs.statSync(log).size:0,buf='',stage=-1,started=Date.now(),failed=false,finished=false;
const child=spawn(process.execPath,[path.join(root,'tools/server-harness.cjs'),'--neoforge259','--base1122'],{cwd:root,stdio:'inherit',windowsHide:true});
function next(){
 if(stage>=0){fs.writeFileSync(path.join(root,'build/compat-1122',steps[stage][0]+'-final.log'),buf);console.log(buf.match(new RegExp(steps[stage][2]+'.*'))?.[0]);}
 buf='';started=Date.now();stage++;
 if(stage===steps.length){finished=true;fs.appendFileSync(cmd,'save-all flush\nstop\n');return;}
 fs.appendFileSync(cmd,(stage===0?'gamerule doMobSpawning false\ngamerule randomTickSpeed 0\nhundredtest prepare\n':'')+steps[stage][1]+'\n');
 console.log('Running 11.22 '+steps[stage][0]);
}
const timer=setInterval(()=>{
 if(!fs.existsSync(log))return;
 const all=fs.readFileSync(log);if(all.length<offset)throw Error('Log truncated');
 buf+=all.subarray(offset).toString();offset=all.length;
 if(finished||failed)return;
 if(/java.lang.AssertionError|Encountered an unexpected exception|An unexpected error occurred trying to execute that command|HUNDRED_\w+ (?:SUMMARY )?FAIL|PERMISSION_TEST FAIL/.test(buf)||Date.now()-started>240000){
  failed=true;fs.writeFileSync(path.join(root,'build/compat-1122/batch-failure.log'),buf);console.error('11.22 batch failed at '+(steps[stage]?.[0]||'startup'));fs.appendFileSync(cmd,'save-all flush\nstop\n');return;
 }
 if(stage<0?buf.includes('Done ('):buf.includes(steps[stage][2]))next();
},500);
child.on('exit',code=>{clearInterval(timer);console.log('11.22 batch '+(finished&&!failed&&code===0?'PASS':'FAIL'));process.exit(finished&&!failed&&code===0?0:1);});
