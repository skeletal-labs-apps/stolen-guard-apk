const canvas=document.querySelector('#hybrid'),ctx=canvas.getContext('2d'),video=document.querySelector('#base'),status=document.querySelector('#status'),W=1080,H=1920;let exporting=false;
const loadImage=src=>new Promise((resolve,reject)=>{const i=new Image();i.onload=()=>resolve(i);i.onerror=reject;i.src=src});
const [home,protection,splash]=await Promise.all([loadImage('../sg_shell_home.png'),loadImage('../sg_protection.png'),loadImage('../sg_splash.png')]);
const clamp=(v,a=0,b=1)=>Math.max(a,Math.min(b,v)),ease=v=>{v=clamp(v);return 1-Math.pow(1-v,4)};
function roundRect(x,y,w,h,r,fill,stroke,line=4){ctx.beginPath();ctx.roundRect(x,y,w,h,r);if(fill){ctx.fillStyle=fill;ctx.fill()}if(stroke){ctx.strokeStyle=stroke;ctx.lineWidth=line;ctx.stroke()}}
function coverVideo(){const vw=video.videoWidth||1080,vh=video.videoHeight||1920,scale=Math.max(W/vw,H/vh),sw=W/scale,sh=H/scale,sx=(vw-sw)/2,sy=(vh-sh)/2;ctx.drawImage(video,sx,sy,sw,sh,0,0,W,H)}
function phoneMockup(image,x,y,w,progress,accent='#dda94f'){
  const h=w*2.08,slide=(1-ease(progress))*180;ctx.save();ctx.globalAlpha=ease(progress);ctx.translate(x+slide,y);ctx.shadowColor='rgba(0,0,0,.55)';ctx.shadowBlur=48;ctx.shadowOffsetY=24;roundRect(0,0,w,h,w*.11,'#0b1418','#31454d',8);ctx.shadowColor='transparent';roundRect(w*.035,w*.035,w*.93,h-w*.07,w*.085,'#071014');ctx.save();ctx.beginPath();ctx.roundRect(w*.055,w*.07,w*.89,h-w*.13,w*.055);ctx.clip();ctx.drawImage(image,w*.055,w*.07,w*.89,h-w*.13);ctx.restore();roundRect(w*.39,w*.035,w*.22,w*.025,w*.012,'#263940');ctx.strokeStyle=accent;ctx.lineWidth=6;ctx.globalAlpha=.65*ease(progress);ctx.beginPath();ctx.arc(w/2,h/2,w*.59,0,Math.PI*2*ease(progress));ctx.stroke();ctx.restore();
}
function badge(text,x,y,progress){ctx.save();ctx.globalAlpha=ease(progress);ctx.translate(x,y+(1-ease(progress))*42);roundRect(0,0,340,86,43,'rgba(7,16,20,.92)','#dda94f',3);ctx.fillStyle='#f7f2e8';ctx.font='800 30px Arial';ctx.textAlign='center';ctx.textBaseline='middle';ctx.fillText(text,170,43);ctx.restore()}
function draw(){ctx.clearRect(0,0,W,H);coverVideo();const t=video.currentTime||0;
  // Preserve the original hook before introducing product imagery.
  if(t>=2.6&&t<7.2){const p=clamp((t-2.6)/.7);phoneMockup(home,590,620,400,p);badge('REAL APP · HOME',650,1510,p)}
  if(t>=7.2&&t<11.4){const p=clamp((t-7.2)/.65);phoneMockup(protection,70,600,400,p);badge('PROTECTION ARMED',90,1510,p)}
  if(t>=11.4){const p=clamp((t-11.4)/.7);phoneMockup(splash,585,670,390,p);badge('BY SKELETAL LABS',640,1530,p)}
  requestAnimationFrame(draw)
}
video.addEventListener('loadeddata',()=>{status.textContent='Ready. Original advert preserved; real mockups added.';video.currentTime=0;video.play().catch(()=>{})});
video.addEventListener('ended',()=>{if(!exporting){video.currentTime=0;video.play().catch(()=>{})}});requestAnimationFrame(draw);
document.querySelector('#restart').onclick=()=>{video.currentTime=0;video.play()};
document.querySelector('#export').onclick=async()=>{if(exporting)return;exporting=true;const chunks=[];video.pause();if(video.currentTime>.05){video.currentTime=0;await new Promise(r=>video.addEventListener('seeked',r,{once:true}))}const canvasStream=canvas.captureStream(60);const sourceStream=video.captureStream?video.captureStream():video.mozCaptureStream();const mixed=new MediaStream([...canvasStream.getVideoTracks(),...sourceStream.getAudioTracks()]);const mime=MediaRecorder.isTypeSupported('video/webm;codecs=vp9,opus')?'video/webm;codecs=vp9,opus':'video/webm';const recorder=new MediaRecorder(mixed,{mimeType:mime,videoBitsPerSecond:14000000});recorder.ondataavailable=e=>{if(e.data.size)chunks.push(e.data)};recorder.onstop=()=>{exporting=false;const blob=new Blob(chunks,{type:mime}),a=document.createElement('a');a.href=URL.createObjectURL(blob);a.download='stolen-guard-original-with-real-mockups.webm';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),5000);status.textContent='Hybrid export complete.'};video.addEventListener('ended',()=>recorder.stop(),{once:true});recorder.start(250);status.textContent='Exporting original advert with real app mockups…';await video.play()};
