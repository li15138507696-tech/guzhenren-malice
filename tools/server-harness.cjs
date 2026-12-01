// Isolated server only. Commands are appended to build/runtime-test/commands.txt.
const fs=require('fs'), path=require('path'), {spawn}=require('child_process');
const nf259=process.argv.includes('--neoforge259');
const v1122=process.argv.includes('--base1122');
const sect=process.argv.includes('--base-sect');
const instinct=process.argv.includes('--instinct');
const testDir=process.argv.find(x=>x.startsWith('--test-dir='))?.slice('--test-dir='.length);
if(testDir&&!/^[a-zA-Z0-9_-]+$/.test(testDir))throw Error('Test directory must be a single project build directory');
const root=path.resolve(__dirname,'..'), dir=path.join(root,'build',testDir||(sect?'runtime-sect-test':instinct?'runtime-instinct-test':v1122?'runtime-1122-test':nf259?'runtime-259-test':process.argv.includes('--combat')?'runtime-combat-test':process.argv.some(x=>x==='--defaults'||x==='--defaults-stopped')?'runtime-default-test':'runtime-test'));
const jdk=fs.readdirSync(path.join(root,'build','tools')).find(s=>s.startsWith('jdk-21'));
const java=path.join(root,'build','tools',jdk,'bin','java.exe');
const out=fs.openSync(path.join(dir,'console.log'),'a');
const child=spawn(java,['-Xms512M','-Xmx3G',...(v1122?['-Dhundred.test1122=true']:[]),...(sect?['-Dhundred.testSect=true']:[]),...(instinct?['-Dhundred.testInstinct=true']:[]),`@libraries/net/neoforged/neoforge/${nf259||instinct?'21.1.259':'21.1.263'}/win_args.txt`,'nogui'],{cwd:dir,stdio:['pipe','pipe','pipe'],windowsHide:true});
let tail='',stopping=false,clientStarted=false,dispatched=false,failed=false,summaryPassed=false,primaryJoined=false,buddyJoined=false,instinctTimeout;
function log(data){fs.writeSync(out,data);tail=(tail+data.toString()).slice(-4096);
  if(tail.includes(instinct?'HUNDRED_INSTINCT SUMMARY PASS':'SUMMARY PASS'))summaryPassed=true;
  if(tail.includes('Encountered an unexpected exception')||tail.includes('java.lang.AssertionError:')||tail.includes('SUMMARY FAIL'))failed=true;
  if(process.argv.includes('--auto-stop')&&!stopping&&(tail.includes('java.lang.AssertionError:')||tail.includes('Encountered an unexpected exception'))){
    stopping=true;child.stdin.write('save-all flush\nstop\n');console.log('Failure observed; graceful save/stop requested');
  }
  if(!dispatched&&tail.includes('Done (')){
    dispatched=true;
    if(instinct){
      child.stdin.write('hundredtest instinct\n');
      instinctTimeout=setTimeout(()=>{
        if(!stopping&&!summaryPassed){failed=true;stopping=true;console.error('Instinct suite timed out');child.stdin.write('stop\n');}
      },180000);
    }
    if(process.argv.includes('--boss'))child.stdin.write('gamerule doMobSpawning false\ngamerule randomTickSpeed 0\n');
    if(process.argv.includes('--permissions')||process.argv.includes('--accessories')||process.argv.includes('--bosslife')||process.argv.includes('--boss')||process.argv.includes('--stress')||process.argv.includes('--soak')||process.argv.includes('--suite')||process.argv.includes('--matrix')||process.argv.includes('--realms')||process.argv.includes('--formation')||process.argv.includes('--pool')||process.argv.includes('--realmdrop')||process.argv.includes('--spawndiag')||process.argv.includes('--rewards')||process.argv.includes('--phases')){
      child.stdin.write('hundredtest prepare\n');
      setTimeout(()=>child.stdin.write(process.argv.includes('--permissions')?'hundredtest permissions\n':process.argv.includes('--accessories')?'hundredtest accessories\n':process.argv.includes('--bosslife')?'hundredtest bosslife\n':process.argv.includes('--boss')?'hundredtest boss\n':process.argv.includes('--pool')?'hundredtest pool\n':process.argv.includes('--formation')?'hundredtest formation\n':process.argv.includes('--spawndiag')?'hundredtest spawndiag\n':process.argv.includes('--rewards')?'hundredtest rewards\n':process.argv.includes('--phases')?'hundredtest phases\n':process.argv.includes('--realmdrop')?'hundredtest realmdrop\n':process.argv.includes('--realms')?'hundredtest realms\n':process.argv.includes('--matrix')?'hundredtest matrix\n':process.argv.includes('--soak')?'hundredtest soak\n':process.argv.includes('--stress')?'hundredtest stress\n':'guzhenren_malice hundred stop\nhundredtest run\n'),2500);
    }
    if(process.argv.includes('--directdrop'))child.stdin.write('hundredtest prepare\nhundredtest directdrop\n');
    if(process.argv.includes('--serverdropaudit'))child.stdin.write('hundredtest prepare\nhundredtest serverdropaudit\n');
    if(process.argv.includes('--bossrestart'))child.stdin.write('hundredtest bossrestart\n');
    if(process.argv.includes('--restart'))child.stdin.write('hundredtest verifyrestart\n');
    if(process.argv.includes('--defaults'))child.stdin.write('hundredtest defaults\n');
    if(process.argv.includes('--defaults-stopped'))child.stdin.write('hundredtest defaultsstopped\n');
    if(process.argv.includes('--combat'))child.stdin.write('hundredtest prepare\n');
  }
  if(process.argv.includes('--auto-stop')&&!stopping&&(tail.includes('HUNDRED_BOSS FAIL')||tail.includes('ACCESSORY_TEST FAIL')||tail.includes('PERMISSION_TEST FAIL')||tail.includes('HUNDRED_INSTINCT SUMMARY FAIL'))){failed=true;stopping=true;child.stdin.write('save-all flush\nstop\n');}
  if(process.argv.includes('--auto-stop')&&!stopping&&summaryPassed){
    stopping=true;child.stdin.write('save-all flush\nstop\n');console.log('Test summary observed; graceful save/stop requested');
  }
  primaryJoined ||= tail.includes('HundredClient joined the game');
  buddyJoined ||= tail.includes('HundredBuddy joined the game');
  if(process.argv.includes('--combat')&&!clientStarted&&primaryJoined&&(!process.argv.includes('--multiplayer')||buddyJoined)){
    clientStarted=true;setTimeout(()=>child.stdin.write(process.argv.includes('--multiplayer')?'hundredtest multicombat\n':'hundredtest combat\n'),2500);
  }
  if(process.argv.includes('--combat')&&!stopping&&tail.includes('HUNDRED_COMBAT FAIL')){
    failed=true;stopping=true;child.stdin.write('save-all flush\nstop\n');
  }
  if(process.argv.includes('--client-smoke')&&!clientStarted&&(tail.includes('HundredClient joined the game')||/GuView\d+ joined the game/.test(tail))){
    clientStarted=true;child.stdin.write(process.argv.includes('--boss-view')?'time set day\nhundredtest prepare\nhundredtest bossview\n':'guzhenren_malice hundred start\nguzhenren_malice hundred setday 100\n');
  }
  if(process.argv.includes('--client-smoke')&&clientStarted&&!stopping&&(tail.includes('HundredClient lost connection')||/GuView\d+ lost connection/.test(tail))){
    stopping=true;child.stdin.write('guzhenren_malice hundred status\nguzhenren_malice hundred stop\nsave-all flush\nstop\n');
  }
}
child.stdout.on('data',log);child.stderr.on('data',log);
let offset=0;
const file=path.join(dir,'commands.txt');fs.writeFileSync(file,'');
console.log(`Isolated server PID=${child.pid}; commands=${file}`);
const timer=setInterval(()=>{const text=fs.readFileSync(file,'utf8');const pending=text.slice(offset);offset=text.length;if(pending)child.stdin.write(pending);},250);
child.on('exit',code=>{clearInterval(timer);clearTimeout(instinctTimeout);fs.closeSync(out);if(process.argv.includes('--auto-stop')&&!summaryPassed)failed=true;console.log(`Server exited ${code}; assertions=${failed?'FAIL':'no failure observed'}`);process.exit(code|| (failed?1:0))});
child.on('error',e=>{clearInterval(timer);console.error(e);process.exit(1)});

