// Separate offline validation client; never reads account tokens or writes an existing gameDir.
const fs=require('fs'),path=require('path'),{spawn}=require('child_process');
const root=path.resolve(__dirname,'..'),mc='D:/game/mcmod/1/.minecraft';
const oldProfile=path.join(mc,'versions/shengxian-0.3.95-model-test/shengxian-0.3.95-model-test.json');
const profile=fs.existsSync(oldProfile)?oldProfile:path.join(mc,'versions/2/2.json');
const profileDir=path.dirname(profile),profileId=path.basename(profile,'.json');
const v1122=process.argv.includes('--base1122');
const testServerDir=process.argv.find(x=>x.startsWith('--server-dir='))?.slice('--server-dir='.length);
const testClientDir=process.argv.find(x=>x.startsWith('--client-dir='))?.slice('--client-dir='.length);
if([testServerDir,testClientDir].some(x=>x&&!/^[a-zA-Z0-9_-]+$/.test(x)))throw Error('Expected project build directory names');
const testPort=process.argv.find(x=>x.startsWith('--port='))?.slice('--port='.length);
if(testPort&&(!/^\d+$/.test(testPort)||Number(testPort)<1024||Number(testPort)>65535))throw Error('Invalid test port');
const nf259=process.argv.includes('--neoforge259');
const solo=process.argv.includes('--singleplayer-permissions');
const profileText=fs.readFileSync(profile,'utf8');
const p=JSON.parse(nf259?profileText.replaceAll('21.1.263','21.1.259'):profileText);
const combat=process.argv.includes('--combat');
const buddy=process.argv.includes('--buddy');
const dir=testClientDir?path.join(root,'build',testClientDir):path.join(root,v1122?'build/runtime-1122-client':solo?'build/runtime-permission-client':nf259?'build/runtime-259-client':buddy?'build/runtime-combat-buddy':combat?'build/runtime-combat-client':'build/runtime-client');fs.mkdirSync(dir,{recursive:true});
const mods=path.join(dir,'mods');fs.mkdirSync(mods,{recursive:true});
const serverMods=testServerDir?path.join(root,'build',testServerDir,'mods'):path.join(root,v1122?'build/runtime-1122-test/mods':nf259?'build/runtime-259-test/mods':'build/runtime-test/mods');
const serverModNames=fs.readdirSync(serverMods);
// Preserve old copies outside the loader's .jar scan when validating a newly versioned addon.
for(const name of fs.readdirSync(mods)){
  if(/^(guzhenren_malice-|蛊界100天-|GuJie100Days-).*\.jar$/.test(name)&&!serverModNames.includes(name))
    fs.renameSync(path.join(mods,name),path.join(mods,name+'.'+Date.now()+'.disabled'));
}
for(const name of serverModNames){
  if(name.endsWith('.jar')&&(solo||name!=='hundred-runtime-tests.jar'))fs.copyFileSync(path.join(serverMods,name),path.join(mods,name));
}
if(combat||nf259)fs.copyFileSync(path.join(root,'build/runtime-client/mods/hundred-client-tests.jar'),path.join(mods,'hundred-client-tests.jar'));
const natives=path.join(dir,'natives');
fs.mkdirSync(natives,{recursive:true});
const nativeSource=path.join(profileDir,profileId+'-natives');
for(const f of fs.readdirSync(nativeSource,{withFileTypes:true})){
  if(f.isFile()&&f.name.endsWith('.dll'))fs.copyFileSync(path.join(nativeSource,f.name),path.join(natives,f.name));
}
fs.writeFileSync(path.join(dir,'options.txt'),'lang:zh_cn\nrenderDistance:4\nsimulationDistance:4\nmaxFps:30\nonboardAccessibility:false\n');
const matches=r=> (!r.os?.name||r.os.name==='windows')&&(!r.os?.arch||r.os.arch==='amd64')&&!r.features;
function allowed(rules){if(!rules)return true;let yes=false;for(const r of rules)if(matches(r))yes=r.action==='allow';return yes;}
const cp=p.libraries.filter(l=>allowed(l.rules)&&l.downloads?.artifact?.path).map(l=>path.join(mc,'libraries',l.downloads.artifact.path));
cp.push(path.join(profileDir,profileId+'.jar'));
const vars={natives_directory:natives,launcher_name:'hundred-isolated-test',launcher_version:'1',classpath:[...new Set(cp)].join(';'),classpath_separator:';',library_directory:path.join(mc,'libraries'),version_name:'hundred-isolated-test',auth_player_name:'HundredClient',game_directory:dir,assets_root:path.join(mc,'assets'),assets_index_name:p.assetIndex.id,auth_uuid:'00000000000000000000000000000100',auth_access_token:'0',clientid:'0',auth_xuid:'0',user_type:'legacy',version_type:'release'};
const replace=s=>s.replace(/\$\{([^}]+)\}/g,(_,k)=>{if(!(k in vars))throw Error('Unknown placeholder '+k);return vars[k];});
if(buddy){vars.auth_player_name='HundredBuddy';vars.auth_uuid='00000000000000000000000000000101';}
if(process.argv.includes('--single-bossbar')||process.argv.includes('--boss-view')||solo)vars.auth_player_name='GuView'+Date.now().toString().slice(-8);
vars.version_name=profileId; // Loader ignoreList must name the actual vanilla client jar.
function flatten(list){return list.flatMap(a=>typeof a==='string'?[a]:allowed(a.rules)?[].concat(a.value):[]).map(replace);}
const args=['-Xms512M','-Xmx3G',...(solo?['-Dhundred.singlePermissions=true']:[]),...(process.argv.includes('--permission-restart')?['-Dhundred.permissionRestart=true']:[]),...(process.argv.includes('--accessories')?['-Dhundred.checkDisabledAccessories=true']:[]),...(process.argv.includes('--boss-view')?['-Dhundred.bossView=true']:[]),...(combat?['-Dhundred.combat=true']:[]),...(buddy?['-Dhundred.buddy=true']:[]),...(process.argv.includes('--single-bossbar')?['-Dhundred.checkSingleBossBar=true']:[]),...flatten(p.arguments.jvm),p.mainClass,...flatten(p.arguments.game),...(solo?['--quickPlaySingleplayer',fs.readFileSync(path.join(root,'build/permission-audit/single-world-name.txt'),'utf8').trim()]:['--quickPlayMultiplayer',testPort?'127.0.0.1:'+testPort:v1122?'127.0.0.1:25592':nf259?'127.0.0.1:25590':combat?'127.0.0.1:25589':'127.0.0.1:25587']),'--width','1000','--height','700'];
const jdk=fs.readdirSync(path.join(root,'build/tools')).find(s=>s.startsWith('jdk-21'));
if(v1122){fs.mkdirSync(path.join(dir,'tmp'),{recursive:true});args.unshift('-Djava.io.tmpdir='+path.join(dir,'tmp'));}
const out=fs.openSync(path.join(dir,'client-console.log'),'a');
const logStart=fs.statSync(path.join(dir,'client-console.log')).size;
const child=spawn(path.join(root,'build/tools',jdk,'bin/java.exe'),args,{cwd:dir,stdio:['ignore',out,out],windowsHide:true});
console.log('Isolated validation client PID='+child.pid);
child.on('exit',code=>{fs.closeSync(out);const failed=fs.readFileSync(path.join(dir,'client-console.log')).subarray(logStart).includes(Buffer.from('HUNDRED_CLIENT FAIL'));console.log('Client exited '+code+(failed?'; client assertions failed':''));process.exit(code||(failed?1:0))});
