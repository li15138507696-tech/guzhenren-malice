// Optional reproducible Java21 bootstrap, confined to this project's build/tools.
const fs=require('fs'),path=require('path'),crypto=require('crypto'),{pipeline}=require('stream/promises'),{Readable}=require('stream'),{spawnSync}=require('child_process');
const root=path.resolve(__dirname,'..'),dir=path.join(root,'build/tools'),archive=path.join(dir,'jdk21.zip');
const url='https://download.visualstudio.microsoft.com/download/pr/c334da97-1c11-44ba-93ac-b056c6ca5ec4/3d94837dbd8905c1e3c3cddf8f7d3531/microsoft-jdk-21.0.13.0.2-windows-x64.zip';
const sha='c5706a9cf482ef1a0622a86eea5b13d557b07f04554572af061e2d02b58c0f99';
(async()=>{
  fs.mkdirSync(dir,{recursive:true});
  if(!fs.existsSync(archive)){
    const response=await fetch(url);if(!response.ok)throw Error('JDK download HTTP '+response.status);
    await pipeline(Readable.fromWeb(response.body),fs.createWriteStream(archive));
  }
  const hash=crypto.createHash('sha256');for await(const data of fs.createReadStream(archive))hash.update(data);
  if(hash.digest('hex')!==sha)throw Error('JDK checksum mismatch; archive will not be extracted');
  const result=spawnSync('powershell.exe',['-NoProfile','-File',path.join(__dirname,'extract-jdk.ps1'),'-Archive',archive,'-Destination',dir],{stdio:'inherit',windowsHide:true});
  if(result.status!==0)throw Error('JDK extraction failed');
  console.log('Pinned Microsoft JDK21 ready in build/tools');
})().catch(e=>{console.error(e);process.exit(1)});
